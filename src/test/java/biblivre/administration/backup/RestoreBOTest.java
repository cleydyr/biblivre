package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.administration.backup.exception.RestoreException;
import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import biblivre.administration.setup.State;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.Updates;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.function.UnsafeRunnable;
import biblivre.core.schemas.SchemaDAO;
import biblivre.core.utils.Constants;
import biblivre.login.InitialAdminPassword;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.tuple.Pair;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

class RestoreBOTest {

    @TempDir Path tempDir;

    @Test
    void restore_whenSchemaRestoreFailsAfterPreRename_restoresOriginalSchemaNames()
            throws Exception {
        File backup = createMinimalBackupZip();

        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(backup);
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        RecordingRestoreService restoreService = new RecordingRestoreService();

        SchemaDAO schemaDAO = mock(SchemaDAO.class);

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setRestoreService(restoreService);
        restoreBO.setSchemaDAO(schemaDAO);

        State.start();

        assertThrows(RestoreException.class, () -> restoreBO.restore(restoreOperation, null));

        verify(schemaDAO).invalidateCache();

        assertTrue(
                restoreService.droppedSchemas.contains("single"),
                "Failed restore must drop the partial schema before renaming the original back");
        assertTrue(
                restoreService.schemaRenames.stream()
                        .anyMatch(RestoreBOTest::renamesTemporarySchemasBackToOriginal),
                "Failed restore left PostgreSQL schemas under temporary names (_schema_timestamp)");
    }

    @Test
    void restore_whenSuccessful_invalidatesSchemaCacheBeforeRunningUpdates() throws Exception {
        File backup = createMinimalBackupZip();

        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(backup);
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        SchemaDAO schemaDAO = mock(SchemaDAO.class);
        Updates updates = mock(Updates.class);

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setInitialAdminPassword(mock(InitialAdminPassword.class));
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setRestoreService(new NoOpRestoreService());
        restoreBO.setSchemaDAO(schemaDAO);
        restoreBO.setUpdates(updates);

        State.start();

        assertTrue(restoreBO.restore(restoreOperation, null));

        // Updates must see the libraries the restore just wrote to global.schemas.
        InOrder inOrder = inOrder(schemaDAO, updates);
        inOrder.verify(schemaDAO).invalidateCache();
        inOrder.verify(updates).globalUpdate();
        inOrder.verify(schemaDAO).list();
    }

    private static boolean renamesTemporarySchemasBackToOriginal(Map<String, String> rename) {
        return rename.entrySet().stream()
                .anyMatch(
                        entry ->
                                entry.getKey().matches("_single_\\d+")
                                        && "single".equals(entry.getValue()));
    }

    private File createMinimalBackupZip() throws Exception {
        File backup = tempDir.resolve("restore-failure.b5bz").toFile();

        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(backup))) {
            zip.putNextEntry(new ZipEntry("single.schema.b5b"));
            zip.write("-- schema\n".getBytes());
            zip.closeEntry();

            zip.putNextEntry(new ZipEntry("single.data.b5b"));
            zip.write("-- data\n".getBytes());
            zip.closeEntry();

            zip.putNextEntry(new ZipEntry("single.media.b5b"));
            zip.write("-- media\n".getBytes());
            zip.closeEntry();
        }

        return backup;
    }

    private static final class StubBackupBO extends BackupBO {
        @Override
        public Set<String> listDatabaseSchemas() {
            return Set.of("global", "single");
        }
    }

    private static class NoOpRestoreService extends RestoreService {
        @Override
        public void inTransaction(UnsafeRunnable work) throws RestoreException {
            try {
                work.run();
            } catch (RestoreException e) {
                throw e;
            } catch (Exception e) {
                throw new RestoreException(e);
            }
        }

        @Override
        public void processSchemaRenames(Map<String, String> renames) throws RestoreException {}

        @Override
        public void processSchemaRestores(
                File path, String extension, String schema, String targetSchema)
                throws RestoreException {}

        @Override
        public void deleteSchemaFromSchemasTable(String schema) {}

        @Override
        public void addSchemaToSchemaTable(String schema, String title) {}

        @Override
        public void dropSchema(String schema) {}

        @Override
        public void deleteAllDigitalMedia(String schema) {}

        @Override
        public void removeNonExistingPGSchemaFromSchemasTable() {}
    }

    private static final class RecordingRestoreService extends RestoreService {
        private final List<Map<String, String>> schemaRenames = new ArrayList<>();
        private final List<String> droppedSchemas = new ArrayList<>();

        @Override
        public void processSchemaRenames(Map<String, String> preRenameSchemas) {
            schemaRenames.add(new HashMap<>(preRenameSchemas));
        }

        @Override
        public void dropSchemaIfExists(String schemaToBeDeleted) {
            droppedSchemas.add(schemaToBeDeleted);
        }

        @Override
        public void processSchemaRestores(
                File path, String extension, String schema, String targetSchema)
                throws RestoreException {
            throw new RestoreException("simulated restore failure");
        }
    }

    @AfterEach
    void unbindSchema() {
        SchemaThreadLocal.remove();
    }

    @Test
    void list_fromALibrary_returnsOnlyItsOwnBackups() throws Exception {
        createSharedFolder();

        assertEquals(Set.of("gba.b5bz"), listedFrom(restoreBO(true), "gba"));
        assertEquals(Set.of("bckv.b5bz", "bckv-media.b5bz"), listedFrom(restoreBO(true), "bckv"));
    }

    @Test
    void list_fromTheGlobalAdministration_returnsEveryBackup() throws Exception {
        createSharedFolder();

        assertEquals(
                Set.of("gba.b5bz", "bckv.b5bz", "bckv-media.b5bz", "all.b5bz", "global.b5bz"),
                listedFrom(restoreBO(true), Constants.GLOBAL_SCHEMA));
    }

    @Test
    void list_onASingleLibraryInstallation_returnsEveryBackup() throws Exception {
        createSharedFolder();

        assertEquals(
                Set.of("gba.b5bz", "bckv.b5bz", "bckv-media.b5bz", "all.b5bz", "global.b5bz"),
                listedFrom(restoreBO(false), "single"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bckv.b5bz", "bckv-media.b5bz", "all.b5bz", "global.b5bz"})
    void getRestoreOperation_ofABackupThatIsNotTheLibrarys_answersAsIfItDidNotExist(String filename)
            throws Exception {
        createSharedFolder();
        SchemaThreadLocal.setSchema("gba");

        RestoreException refused =
                assertThrows(
                        RestoreException.class,
                        () -> restoreBO(true).getRestoreOperation(filename));
        RestoreException missing =
                assertThrows(
                        RestoreException.class,
                        () -> restoreBO(true).getRestoreOperation("missing.b5bz"));

        assertEquals(missing.getMessage(), refused.getMessage());
    }

    @Test
    void getRestoreOperation_acceptsOwnBackupsAndAnyFromGlobalOrSingleLibrary() throws Exception {
        createSharedFolder();

        SchemaThreadLocal.setSchema("gba");
        assertEquals(
                "gba.b5bz", restoreBO(true).getRestoreOperation("gba.b5bz").getBackup().getName());

        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);
        assertTrue(restoreBO(true).getRestoreOperation("bckv.b5bz").isValid());

        SchemaThreadLocal.setSchema("single");
        assertTrue(restoreBO(false).getRestoreOperation("bckv.b5bz").isValid());
    }

    @Test
    void getRestoreOperation_outsideTheBackupFolder_isRefused() throws Exception {
        createBackup("gba.b5bz", "full", "global", "gba");
        Path folder = Files.createDirectory(tempDir.resolve("folder"));
        SchemaThreadLocal.setSchema("gba");

        assertThrows(
                RestoreException.class,
                () -> restoreBO(true, folder).getRestoreOperation("../gba.b5bz"));
    }

    @Test
    void upload_ofABackupTakenUnderAnotherName_belongsOnlyToTheUploadingLibrary() throws Exception {
        RestoreBO restoreBO = restoreBO(true);
        SchemaThreadLocal.setSchema("gba");
        String filename = restoreBO.newUploadFileName("b5bz");
        createBackup(filename, "full", "global", "bckv");

        assertTrue(restoreBO.getRestoreOperation(filename).getSchemas().containsKey("bckv"));
        assertEquals(Set.of(filename), listedFrom(restoreBO, "gba"));
        assertEquals(Set.of(filename), listedFrom(restoreBO, Constants.GLOBAL_SCHEMA));

        // Not even the library the backup is named after: it may come from another installation.
        assertEquals(Set.of(), listedFrom(restoreBO, "bckv"));
        SchemaThreadLocal.setSchema("bckv");
        assertThrows(RestoreException.class, () -> restoreBO.getRestoreOperation(filename));
    }

    @Test
    void upload_fromTheGlobalAdministration_isNotVisibleToLibraries() throws Exception {
        RestoreBO restoreBO = restoreBO(true);
        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);
        String filename = restoreBO.newUploadFileName("b5bz");
        createBackup(filename, "full", "global", "gba");

        assertEquals(Set.of(), listedFrom(restoreBO, "gba"));
        assertEquals(Set.of(filename), listedFrom(restoreBO, Constants.GLOBAL_SCHEMA));
    }

    @Test
    void restore_ofABackupNamedAfterAnotherLibrary_keepsThatLibraryRegistered() throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "gba"));

        List<String> unregistered = new ArrayList<>();

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setInitialAdminPassword(mock(InitialAdminPassword.class));
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setRestoreService(
                new NoOpRestoreService() {
                    @Override
                    public void deleteSchemaFromSchemasTable(String schema) {
                        unregistered.add(schema);
                    }
                });
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));
        restoreBO.setUpdates(mock(Updates.class));

        State.start();

        assertTrue(restoreBO.restore(restoreOperation, null));
        assertFalse(unregistered.contains("single"));
    }

    private void createSharedFolder() throws Exception {
        createBackup("gba.b5bz", "full", "global", "gba");
        createBackup("bckv.b5bz", "exclude_digital_media", "global", "bckv");
        createBackup("bckv-media.b5bz", "digital_media_only", "global", "bckv");
        createBackup("all.b5bz", "full", "global", "gba", "bckv");
        createBackup("global.b5bz", "full", "global");
    }

    private void createBackup(String filename, String type, String... schemas) throws Exception {
        JSONObject schemasJson = new JSONObject();

        for (String schema : schemas) {
            schemasJson.put(schema, new JSONObject(Map.of("left", schema, "right", "")));
        }

        JSONObject metadata =
                new JSONObject()
                        .put("schemas", schemasJson)
                        .put("type", type)
                        .put("backup_scope", "single_schema_from_multi_schema");

        try (ZipOutputStream zip =
                new ZipOutputStream(Files.newOutputStream(tempDir.resolve(filename)))) {
            zip.putNextEntry(new ZipEntry("backup.meta"));
            zip.write(metadata.toString().getBytes());
            zip.closeEntry();
        }
    }

    private RestoreBO restoreBO(boolean multipleSchemas) {
        return restoreBO(multipleSchemas, tempDir);
    }

    private static RestoreBO restoreBO(boolean multipleSchemas, Path folder) {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.isMultipleSchemasEnabled()).thenReturn(multipleSchemas);

        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    public File getServerBackupDestination() {
                        return folder.toFile();
                    }
                };
        backupBO.setConfigurationBO(configurationBO);

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(backupBO);
        return restoreBO;
    }

    private static Set<String> listedFrom(RestoreBO restoreBO, String schema) {
        return SchemaThreadLocal.withSchema(
                schema,
                () ->
                        restoreBO.list().stream()
                                .map(operation -> operation.getBackup().getName())
                                .collect(Collectors.toSet()));
    }

    @Test
    void restore_whenMovingLibrariesAsideFails_dropsNoLibraryThatWasNotMoved() throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "gba"));

        List<String> dropped = new ArrayList<>();
        List<Map<String, String>> renames = new ArrayList<>();

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(
                new BackupBO() {
                    @Override
                    public Set<String> listDatabaseSchemas() {
                        return Set.of("global", "single", "gba");
                    }
                });
        restoreBO.setRestoreService(
                new NoOpRestoreService() {
                    @Override
                    public void processSchemaRenames(Map<String, String> names)
                            throws RestoreException {
                        if (names.containsKey("single")) {
                            throw new RestoreException("lock timeout");
                        }

                        renames.add(new HashMap<>(names));
                    }

                    @Override
                    public void dropSchemaIfExists(String schema) {
                        dropped.add(schema);
                    }
                });
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));

        State.start();

        assertThrows(RestoreException.class, () -> restoreBO.restore(restoreOperation, null));

        assertEquals(List.of(), dropped);

        // Whatever was moved aside before the failure is moved back, and nothing else.
        Set<String> away = new HashSet<>();
        for (Map<String, String> rename : renames) {
            rename.forEach(
                    (from, to) -> {
                        if (!away.remove(from)) {
                            away.add(to);
                        }
                    });
        }
        assertEquals(Set.of(), away);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a/../../outside", "a/b", "/../../outside"})
    void newUploadFile_neverLeavesTheBackupFolder(String schema) throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("folder"));
        SchemaThreadLocal.setSchema(schema);

        assertThrows(
                ValidationException.class, () -> restoreBO(true, folder).newUploadFile("b5bz"));
    }

    @Test
    void newUploadFile_isDirectlyInsideTheBackupFolder() {
        SchemaThreadLocal.setSchema("gba");

        assertEquals(tempDir.toFile(), restoreBO(true).newUploadFile("b5bz").getParentFile());
    }

    @Test
    void restoreOperation_readsTheDateWithOrWithoutATimeZone() {
        JSONObject metadata =
                new JSONObject()
                        .put("schemas", new JSONObject())
                        .put("type", "full")
                        .put("backup_scope", "single_schema");

        for (String created : List.of("2026-12-28T21:20:57", "2026-12-28T21:20:57.000+0000")) {
            RestoreOperation operation = new RestoreOperation(metadata.put("created", created));

            assertTrue(operation.isValid());
            assertTrue(operation.getCreated().getTime() > 0, created);
        }

        assertFalse(new RestoreOperation(metadata.put("created", "yesterday")).isValid());
    }

    @Test
    void restore_whenItFails_deletesTheUnpackedBackup() throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        List<File> unpacked = new ArrayList<>();

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));
        restoreBO.setRestoreService(
                new RestoreService() {
                    @Override
                    public void processSchemaRenames(Map<String, String> renames) {}

                    @Override
                    public void dropSchemaIfExists(String schema) {}

                    @Override
                    public void processSchemaRestores(
                            File path, String extension, String schema, String targetSchema)
                            throws RestoreException {
                        assertTrue(path.exists());
                        unpacked.add(path);
                        throw new RestoreException("bad SQL");
                    }
                });

        State.start();

        assertThrows(RestoreException.class, () -> restoreBO.restore(restoreOperation, null));

        assertEquals(1, unpacked.size());
        assertFalse(unpacked.getFirst().exists());
    }

    @Test
    void restore_whenARenameTakesEffectButReportsAFailure_isStillReverted() throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        Set<String> database = new HashSet<>(Set.of("global", "single"));

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(
                new BackupBO() {
                    @Override
                    public Set<String> listDatabaseSchemas() {
                        return Set.copyOf(database);
                    }
                });
        restoreBO.setRestoreService(
                new NoOpRestoreService() {
                    @Override
                    public void processSchemaRenames(Map<String, String> names)
                            throws RestoreException {
                        for (Map.Entry<String, String> name : names.entrySet()) {
                            database.remove(name.getKey());
                            database.add(name.getValue());

                            if (name.getKey().equals("single")) {
                                throw new RestoreException("connection lost during commit");
                            }
                        }
                    }

                    @Override
                    public void dropSchemaIfExists(String schema) {
                        database.remove(schema);
                    }
                });
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));

        State.start();

        assertThrows(RestoreException.class, () -> restoreBO.restore(restoreOperation, null));

        assertEquals(Set.of("global", "single"), database);
    }

    /** The previous data is only dropped once the restored library is registered. */
    @Test
    void restore_whenTheLibraryCannotBeRegistered_putsThePreviousDataBack() throws Exception {
        assertPreviousDataIsBackAfter(
                new NoOpRestoreService() {
                    @Override
                    public void addSchemaToSchemaTable(String schema, String title) {
                        throw new IllegalStateException("bad title");
                    }
                });
    }

    @Test
    void restore_afterAnError_putsThePreviousDataBack() throws Exception {
        assertPreviousDataIsBackAfter(
                new NoOpRestoreService() {
                    @Override
                    public void processSchemaRestores(
                            File path, String extension, String schema, String targetSchema) {
                        throw new StackOverflowError();
                    }
                });
    }

    private void assertPreviousDataIsBackAfter(RestoreService failing) throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        RestoreService restoreService = spy(failing);
        doNothing().when(restoreService).dropSchemaIfExists(anyString());

        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));
        restoreBO.setRestoreService(restoreService);

        State.start();

        assertThrows(RestoreException.class, () -> restoreBO.restore(restoreOperation, null));

        verify(restoreService, never()).dropSchema(anyString());
        verify(restoreService).dropSchemaIfExists("single");
        verify(restoreService, atLeastOnce())
                .processSchemaRenames(
                        argThat(RestoreBOTest::renamesTemporarySchemasBackToOriginal));
    }

    @Test
    void list_ordersByDateWithUndatedBackupsLast() throws Exception {
        writeDatedBackup("b.b5bz", null);
        writeDatedBackup("a.b5bz", "2020-01-01T00:00:00");
        writeDatedBackup("c.b5bz", "2021-01-01T00:00:00");

        List<String> names =
                SchemaThreadLocal.withSchema(
                        Constants.GLOBAL_SCHEMA,
                        () ->
                                restoreBO(true).list().stream()
                                        .map(operation -> operation.getBackup().getName())
                                        .toList());

        assertEquals(List.of("c.b5bz", "a.b5bz", "b.b5bz"), names);
    }

    private void writeDatedBackup(String filename, String created) throws Exception {
        JSONObject metadata =
                new JSONObject()
                        .put("schemas", new JSONObject())
                        .put("type", "full")
                        .put("backup_scope", "single_schema")
                        .putOpt("created", created);

        try (ZipOutputStream zip =
                new ZipOutputStream(new FileOutputStream(tempDir.resolve(filename).toFile()))) {
            zip.putNextEntry(new ZipEntry("backup.meta"));
            zip.write(metadata.toString().getBytes());
            zip.closeEntry();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "'a\"; DROP SCHEMA other; --', gba",
        "../x, gba",
        "single, 'a\"; DROP SCHEMA other; --'",
        "single, information_schema",
        "single, pg_catalog",
        "single, public",
        "global, gba",
        "single, global",
        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa, gba",
        "single, aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    })
    void restore_refusesUnsafeSchemaNames(String source, String target) throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of(source, Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of(source, target));

        RestoreService restoreService = mock(RestoreService.class);
        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));
        restoreBO.setRestoreService(restoreService);

        assertThrows(ValidationException.class, () -> restoreBO.restore(restoreOperation, null));

        verifyNoInteractions(restoreService);
    }

    @Test
    void restore_refusesASchemaThatIsNotInTheBackup() throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("other", "single"));

        assertThrows(
                ValidationException.class, () -> new RestoreBO().restore(restoreOperation, null));
    }

    @Test
    void getRestoreOperation_ofABackupWithAnUnsafeSchemaName_isNotValid() throws Exception {
        createBackup("bad.b5bz", "full", "../x");

        RestoreOperation operation =
                SchemaThreadLocal.withSchema(
                        Constants.GLOBAL_SCHEMA,
                        () -> restoreBO(true).getRestoreOperation("bad.b5bz"));

        assertFalse(operation.isValid());
    }

    @Test
    void restore_whenAStatementIsRefused_putsTheLibraryBackAndSaysTheFileIsInvalid()
            throws Exception {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setBackup(createMinimalBackupZip());
        restoreOperation.setSchemas(Map.of("single", Pair.of("Library", "Subtitle")));
        restoreOperation.setRestoreSchemas(Map.of("single", "single"));

        List<Map<String, String>> renames = new ArrayList<>();
        RestoreBO restoreBO = new RestoreBO();
        restoreBO.setBackupBO(new StubBackupBO());
        restoreBO.setSchemaDAO(mock(SchemaDAO.class));
        restoreBO.setRestoreService(
                new NoOpRestoreService() {
                    @Override
                    public void processSchemaRenames(Map<String, String> names) {
                        renames.add(new HashMap<>(names));
                    }

                    @Override
                    public void dropSchemaIfExists(String schema) {}

                    @Override
                    public void processSchemaRestores(
                            File path, String extension, String schema, String targetSchema)
                            throws RestoreException {
                        throw new RestoreStatementRefusedException("DROP SCHEMA other;");
                    }
                });

        State.start();

        ValidationException refusal =
                assertThrows(
                        ValidationException.class, () -> restoreBO.restore(restoreOperation, null));

        assertEquals(
                "administration.maintenance.backup.error.corrupted_backup_file",
                refusal.getMessage());
        assertTrue(renames.stream().anyMatch(RestoreBOTest::renamesTemporarySchemasBackToOriginal));
    }
}
