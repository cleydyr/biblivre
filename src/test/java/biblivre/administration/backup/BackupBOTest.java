package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.exceptions.DAOException;
import biblivre.core.file.BiblivreFile;
import biblivre.core.file.DiskFile;
import biblivre.core.utils.Constants;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaDTO;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.tuple.Pair;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BackupBOTest {

    @TempDir Path tempDir;

    @Test
    void backup_whenPgDumpIsMissing_fails() {
        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    File pgDumpExecutable() {
                        return null;
                    }
                };

        BackupException exception =
                assertThrows(BackupException.class, () -> backupBO.backup(backupDto()));

        assertEquals("pg_dump not found", exception.getMessage());
    }

    @Test
    void dumpDatabase_whenProcessExitsWithError_fails() {
        BackupBO backupBO = new BackupBO();

        BackupException exception =
                assertThrows(
                        BackupException.class,
                        () -> backupBO.dumpDatabase(new ProcessBuilder("/usr/bin/false")));

        assertEquals("pg_dump exited with status 1", exception.getMessage());
    }

    @Test
    void dumpDatabase_whenProcessCannotStart_fails() {
        BackupBO backupBO = new BackupBO();

        BackupException exception =
                assertThrows(
                        BackupException.class,
                        () ->
                                backupBO.dumpDatabase(
                                        new ProcessBuilder(
                                                tempDir.resolve("missing-pg-dump").toString())));

        assertEquals("can't start pg_dump", exception.getMessage());
        assertInstanceOf(IOException.class, exception.getCause());
    }

    @Test
    void dumpDatabase_whenProcessSucceeds_completes() throws Exception {
        new BackupBO().dumpDatabase(new ProcessBuilder("/usr/bin/true"));
    }

    @Test
    void exportDigitalMedia_whenCopyFails_stopsAndFails() throws Exception {
        DigitalMediaDTO first = media(1, "a.pdf");
        DigitalMediaDTO second = media(2, "b.pdf");
        BiblivreFile firstFile = mock(BiblivreFile.class);
        BiblivreFile secondFile = mock(BiblivreFile.class);
        doThrow(new IOException("disk full")).when(firstFile).copy(any());

        DigitalMediaBO digitalMediaBO = mock(DigitalMediaBO.class);
        when(digitalMediaBO.list()).thenReturn(List.of(first, second));
        when(digitalMediaBO.load(1, "a.pdf")).thenReturn(firstFile);
        when(digitalMediaBO.load(2, "b.pdf")).thenReturn(secondFile);

        BackupBO backupBO = new BackupBO();
        backupBO.setDigitalMediaBO(digitalMediaBO);

        BackupException exception =
                assertThrows(
                        BackupException.class,
                        () -> backupBO.exportDigitalMedia("single", tempDir.toFile()));

        assertEquals("can't export digital media 1 from schema single", exception.getMessage());
        assertInstanceOf(IOException.class, exception.getCause());
        verify(digitalMediaBO, never()).load(2, "b.pdf");
    }

    @Test
    void exportDigitalMedia_whenFileIsMissing_fails() {
        DigitalMediaDTO media = media(4, "gone.pdf");
        DigitalMediaBO digitalMediaBO = mock(DigitalMediaBO.class);
        when(digitalMediaBO.list()).thenReturn(List.of(media));
        when(digitalMediaBO.load(4, "gone.pdf")).thenReturn(null);

        BackupBO backupBO = new BackupBO();
        backupBO.setDigitalMediaBO(digitalMediaBO);

        BackupException exception =
                assertThrows(
                        BackupException.class,
                        () -> backupBO.exportDigitalMedia("single", tempDir.toFile()));

        assertTrue(exception.getMessage().contains("gone.pdf"));
    }

    @Test
    void exportDigitalMedia_readsTheExportedLibraryNotTheRequestSchema() throws Exception {
        DigitalMediaDTO media = media(7, "cover.png");
        BiblivreFile file = mock(BiblivreFile.class);
        List<String> listSchemas = new ArrayList<>();
        List<String> loadSchemas = new ArrayList<>();

        DigitalMediaBO digitalMediaBO = mock(DigitalMediaBO.class);
        when(digitalMediaBO.list())
                .thenAnswer(
                        invocation -> {
                            listSchemas.add(SchemaThreadLocal.get());
                            return List.of(media);
                        });
        when(digitalMediaBO.load(7, "cover.png"))
                .thenAnswer(
                        invocation -> {
                            loadSchemas.add(SchemaThreadLocal.get());
                            return file;
                        });

        BackupBO backupBO = new BackupBO();
        backupBO.setDigitalMediaBO(digitalMediaBO);

        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);

        try {
            backupBO.exportDigitalMedia("gba", tempDir.toFile());

            assertEquals(List.of("gba"), listSchemas);
            assertEquals(List.of("gba"), loadSchemas);
            assertEquals(Constants.GLOBAL_SCHEMA, SchemaThreadLocal.get());
        } finally {
            SchemaThreadLocal.remove();
        }
    }

    @Test
    void exportDigitalMedia_whenExportFails_restoresTheRequestSchema() {
        DigitalMediaBO digitalMediaBO = mock(DigitalMediaBO.class);
        when(digitalMediaBO.list()).thenThrow(new DAOException(new SQLException("boom")));

        BackupBO backupBO = new BackupBO();
        backupBO.setDigitalMediaBO(digitalMediaBO);

        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);

        try {
            assertThrows(
                    DAOException.class, () -> backupBO.exportDigitalMedia("gba", tempDir.toFile()));

            assertEquals(Constants.GLOBAL_SCHEMA, SchemaThreadLocal.get());
        } finally {
            SchemaThreadLocal.remove();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "global, FULL, false",
        "gba, FULL, true",
        "global, EXCLUDE_DIGITAL_MEDIA, false",
        "gba, EXCLUDE_DIGITAL_MEDIA, false",
        "global, DIGITAL_MEDIA_ONLY, false",
        "gba, DIGITAL_MEDIA_ONLY, true"
    })
    void shouldDumpMedia_onlyForLibrarySchemasOfMediaBackups(
            String schema, BackupType type, boolean expected) {
        assertEquals(expected, BackupBO.shouldDumpMedia(schema, type));
    }

    @Test
    void schemaBackupDirectory_whenSchemaIsValid_resolvesInsideTempDir() throws Exception {
        File directory = BackupBO.schemaBackupDirectory(tempDir.toFile(), "single");

        assertEquals(tempDir.toAbsolutePath().normalize().resolve("single").toFile(), directory);
    }

    @ParameterizedTest
    @ValueSource(strings = {"..", "../escape", "single/../../escape", ".", "/etc"})
    void schemaBackupDirectory_whenSchemaEscapesTempDir_fails(String schema) {
        BackupException exception =
                assertThrows(
                        BackupException.class,
                        () -> BackupBO.schemaBackupDirectory(tempDir.toFile(), schema));

        assertEquals("invalid schema name for backup: " + schema, exception.getMessage());
    }

    @Test
    void backup_writesTheFinishedBackupIntoTheBackupFolder() throws Exception {
        BackupDAO backupDAO = mock(BackupDAO.class);
        BackupBO backupBO = backupBOWritingTo(tempDir, backupDAO, null);
        BackupDTO dto = backupDto();
        dto.setCurrentStep(0);

        backupBO.backup(dto);

        File backup = dto.getBackup();
        assertEquals(tempDir.toFile(), backup.getParentFile());
        assertTrue(backup.getName().matches("Biblivre Backup .* Full\\.b5bz"), backup.getName());
        assertEquals(List.of(backup.getName()), filesIn(tempDir));
        assertEquals(1, dto.getCurrentStep());
        verify(backupDAO).save(dto);

        try (ZipFile zip = new ZipFile(backup)) {
            assertNotNull(zip.getEntry("backup.meta"));
        }
    }

    @Test
    void backup_whenWritingFails_leavesNothingInTheBackupFolder() throws Exception {
        BackupDAO backupDAO = mock(BackupDAO.class);
        BackupBO backupBO =
                backupBOWritingTo(tempDir, backupDAO, new BackupException("pg_dump failed"));
        BackupDTO dto = backupDto();
        dto.setCurrentStep(0);

        BackupException exception = assertThrows(BackupException.class, () -> backupBO.backup(dto));

        assertEquals("pg_dump failed", exception.getMessage());
        assertEquals(List.of(), filesIn(tempDir));
        assertNull(dto.getBackup());
        assertEquals(0, dto.getCurrentStep());
        verify(backupDAO, never()).save(any());
    }

    @Test
    void startBackup_runsTheBackupInTheBackgroundUnderTheCallersSchema() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> schemaSeen = new AtomicReference<>();
        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    public void backup(BackupDTO dto) throws BackupException {
                        schemaSeen.set(SchemaThreadLocal.get());
                        await(release);
                        dto.setCurrentStep(dto.getSteps());
                    }
                };
        BackupDTO dto = startedBackupDto(7);

        try {
            SchemaThreadLocal.withSchema(
                    "gba",
                    () -> {
                        assertTrue(backupBO.startBackup(dto));
                        assertEquals(BackupBO.JobState.RUNNING, backupBO.getJobState(dto));
                        assertFalse(backupBO.startBackup(startedBackupDto(8)));
                    });

            release.countDown();

            awaitState(backupBO, "gba", dto, BackupBO.JobState.COMPLETE);
            assertEquals("gba", schemaSeen.get());
        } finally {
            release.countDown();
            backupBO.shutdownBackupExecutor();
        }
    }

    @Test
    void startBackup_whenTheBackupFails_reportsFailed() throws Exception {
        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    public void backup(BackupDTO dto) throws BackupException {
                        throw new BackupException("pg_dump failed");
                    }
                };
        BackupDTO dto = startedBackupDto(7);

        try {
            SchemaThreadLocal.withSchema("gba", () -> assertTrue(backupBO.startBackup(dto)));

            awaitState(backupBO, "gba", dto, BackupBO.JobState.FAILED);

            // The schema is free for a new backup once the failed one is over.
            SchemaThreadLocal.withSchema(
                    "gba", () -> assertTrue(backupBO.startBackup(startedBackupDto(8))));
        } finally {
            backupBO.shutdownBackupExecutor();
        }
    }

    @Test
    void getJobState_whenTheBackupIsNotRunningHere_reportsFailed() {
        BackupBO backupBO = new BackupBO();
        BackupDTO interrupted = startedBackupDto(7);
        interrupted.setCurrentStep(1);
        BackupDTO finished = startedBackupDto(8);
        finished.setCurrentStep(finished.getSteps());

        SchemaThreadLocal.withSchema(
                "gba",
                () -> {
                    assertEquals(BackupBO.JobState.FAILED, backupBO.getJobState(interrupted));
                    assertEquals(BackupBO.JobState.COMPLETE, backupBO.getJobState(finished));
                });

        backupBO.shutdownBackupExecutor();
    }

    @Test
    void getJobState_keepsTheSameIdInDifferentSchemasApart() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    public void backup(BackupDTO dto) throws BackupException {
                        await(release);
                    }
                };

        try {
            SchemaThreadLocal.withSchema(
                    "gba", () -> assertTrue(backupBO.startBackup(startedBackupDto(7))));

            SchemaThreadLocal.withSchema(
                    "other",
                    () ->
                            assertEquals(
                                    BackupBO.JobState.FAILED,
                                    backupBO.getJobState(startedBackupDto(7))));
        } finally {
            release.countDown();
            backupBO.shutdownBackupExecutor();
        }
    }

    private static BackupDTO startedBackupDto(int id) {
        BackupDTO dto = backupDto();
        dto.setId(id);
        dto.setCurrentStep(0);
        dto.setSteps(3);
        return dto;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitState(
            BackupBO backupBO, String schema, BackupDTO dto, BackupBO.JobState expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        BackupBO.JobState state = null;

        while (System.nanoTime() < deadline) {
            state = SchemaThreadLocal.withSchema(schema, () -> backupBO.getJobState(dto));

            if (state == expected) {
                return;
            }

            Thread.sleep(10);
        }

        assertEquals(expected, state);
    }

    @Test
    void publish_movesThePartialFileToItsFinalName() throws Exception {
        Path partial = Files.writeString(tempDir.resolve(".biblivre-backup-1.partial"), "new");

        Path published = BackupBO.publish(partial, tempDir, "Backup.b5bz");

        assertEquals(tempDir.resolve("Backup.b5bz"), published);
        assertEquals("new", Files.readString(published));
        assertFalse(Files.exists(partial));
    }

    @Test
    void publish_whenNameIsTaken_keepsTheExistingBackups() throws Exception {
        Files.writeString(tempDir.resolve("Backup.b5bz"), "first");
        Files.writeString(tempDir.resolve("Backup (2).b5bz"), "second");
        Path partial = Files.writeString(tempDir.resolve(".biblivre-backup-1.partial"), "third");

        Path published = BackupBO.publish(partial, tempDir, "Backup.b5bz");

        assertEquals(tempDir.resolve("Backup (3).b5bz"), published);
        assertEquals("first", Files.readString(tempDir.resolve("Backup.b5bz")));
        assertEquals("second", Files.readString(tempDir.resolve("Backup (2).b5bz")));
        assertEquals("third", Files.readString(published));
    }

    @Test
    void backupFileName_usesTheDateAndType() {
        Date date =
                Date.from(
                        LocalDateTime.of(2026, 11, 30, 14, 14, 14)
                                .atZone(ZoneId.systemDefault())
                                .toInstant());

        assertEquals(
                "Biblivre Backup 2026-11-30 14h14m14s Full.b5bz",
                BackupBO.backupFileName(BackupType.FULL, date));
        assertEquals(
                "Biblivre Backup 2026-11-30 14h14m14s Digital_media_only.b5bz",
                BackupBO.backupFileName(BackupType.DIGITAL_MEDIA_ONLY, date));
    }

    private static BackupBO backupBOWritingTo(
            Path destination, BackupDAO backupDAO, BackupException failure) {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.getString(Constants.CONFIG_BACKUP_PATH))
                .thenReturn(destination.toString());

        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    File pgDumpExecutable() {
                        return new File("pg_dump");
                    }

                    @Override
                    void writeBackupContents(BackupDTO dto, File tmpDir)
                            throws BackupException, IOException {
                        if (failure != null) {
                            throw failure;
                        }

                        Files.writeString(tmpDir.toPath().resolve("backup.meta"), "{}");
                    }
                };

        backupBO.setConfigurationBO(configurationBO);
        backupBO.setBackupDAO(backupDAO);

        return backupBO;
    }

    private static List<String> filesIn(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    private static BackupDTO backupDto() {
        return new BackupDTO(
                Map.of("single", Pair.of("Library", "Subtitle")),
                BackupType.FULL,
                BackupScope.SINGLE_SCHEMA);
    }

    private static DigitalMediaDTO media(int id, String name) {
        DigitalMediaDTO media = new DigitalMediaDTO();
        media.setId(id);
        media.setName(name);
        return media;
    }

    @Test
    void backupHistory_fromALibrary_leavesOutRowsOfOtherLibraries() {
        BackupDTO foreign = historyRow(1, "global", "bckv");
        BackupDTO everyLibrary = historyRow(2, "global", "gba", "bckv");
        BackupDTO own = historyRow(3, "global", "gba");
        BackupBO backupBO = backupBOWithHistory(true, foreign, everyLibrary, own);

        SchemaThreadLocal.withSchema(
                "gba",
                () -> {
                    assertEquals(List.of(own), backupBO.list());
                    assertEquals(own, backupBO.getLastBackup());
                    assertEquals(own, backupBO.get(3));
                    assertNull(backupBO.get(1));
                    assertNull(backupBO.get(2));
                    assertNull(backupBO.get(99));
                });
    }

    @Test
    void backupHistory_fromGlobalOrASingleLibraryInstallation_isComplete() {
        BackupDTO first = historyRow(1, "global", "bckv");
        BackupDTO second = historyRow(2, "global", "gba", "bckv");

        SchemaThreadLocal.withSchema(
                Constants.GLOBAL_SCHEMA,
                () ->
                        assertEquals(
                                List.of(first, second),
                                backupBOWithHistory(true, first, second).list()));
        SchemaThreadLocal.withSchema(
                "single",
                () -> {
                    BackupBO backupBO = backupBOWithHistory(false, first, second);

                    assertEquals(List.of(first, second), backupBO.list());
                    assertEquals(first, backupBO.get(1));
                });
    }

    private static BackupBO backupBOWithHistory(boolean multipleSchemas, BackupDTO... rows) {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.isMultipleSchemasEnabled()).thenReturn(multipleSchemas);

        BackupDAO backupDAO = mock(BackupDAO.class);
        when(backupDAO.list()).thenReturn(List.of(rows));

        for (BackupDTO row : rows) {
            when(backupDAO.get(row.getId())).thenReturn(row);
        }

        BackupBO backupBO = new BackupBO();
        backupBO.setConfigurationBO(configurationBO);
        backupBO.setBackupDAO(backupDAO);
        return backupBO;
    }

    private static BackupDTO historyRow(int id, String... schemas) {
        Map<String, Pair<String, String>> map = new HashMap<>();

        for (String schema : schemas) {
            map.put(schema, Pair.of("Library", ""));
        }

        BackupDTO dto = new BackupDTO(map, BackupType.FULL, BackupScope.MULTI_SCHEMA);
        dto.setId(id);
        return dto;
    }

    @ParameterizedTest
    @CsvSource({
        // schema + data for each schema, media for each library, zip
        "FULL, gba, 4",
        "FULL, global;gba, 6",
        "EXCLUDE_DIGITAL_MEDIA, gba, 3",
        "EXCLUDE_DIGITAL_MEDIA, global;gba, 5",
        "DIGITAL_MEDIA_ONLY, gba, 2",
        "DIGITAL_MEDIA_ONLY, global;gba, 2"
    })
    void prepare_countsTheStepsTheBackupWillTake(BackupType type, String schemas, int steps) {
        BackupDAO backupDAO = mock(BackupDAO.class);
        when(backupDAO.save(any())).thenReturn(true);
        BackupBO backupBO = new BackupBO();
        backupBO.setBackupDAO(backupDAO);

        BackupDTO dto =
                backupBO.prepare(
                        historyRow(1, schemas.split(";")).getSchemas(),
                        type,
                        BackupScope.SINGLE_SCHEMA_FROM_MULTI_SCHEMA);

        assertEquals(steps, dto.getSteps());
    }

    @Test
    void getDownloadFile_ofAnOldLibraryBackup_leavesTheGlobalSchemaOut() throws Exception {
        BackupDTO dto = oldLibraryBackup();
        BackupBO backupBO = backupBOWithHistory(true, dto);

        DiskFile file = SchemaThreadLocal.withSchema("gba", () -> backupBO.getDownloadFile(dto));
        Path received = tempDir.resolve("received.zip");

        try (file;
                OutputStream out = Files.newOutputStream(received)) {
            file.copy(out);
        }

        assertEquals("old.b5bz", file.getName());
        assertEquals(dto.getBackup().lastModified(), file.getLastModified());
        assertFalse(file.exists(), "the temporary copy must be deleted once sent");

        try (ZipFile zip = new ZipFile(received.toFile())) {
            Set<String> names = new TreeSet<>();
            zip.stream().forEach(entry -> names.add(entry.getName()));

            assertEquals(Set.of("backup.meta", "gba.data.b5b", "gba/1_a.pdf"), names);
            assertEquals(
                    "content of gba.data.b5b",
                    new String(zip.getInputStream(zip.getEntry("gba.data.b5b")).readAllBytes()));

            JSONObject metadata =
                    new JSONObject(
                            new String(
                                    zip.getInputStream(zip.getEntry("backup.meta"))
                                            .readAllBytes()));
            assertEquals(Set.of("gba"), metadata.getJSONObject("schemas").keySet());
            assertTrue(new RestoreOperation(metadata).isValid());
        }
    }

    @ParameterizedTest
    @CsvSource({"true, global", "false, single"})
    void getDownloadFile_fromGlobalOrASingleLibraryInstallation_sendsTheOriginal(
            boolean multipleSchemas, String schema) throws Exception {
        BackupDTO dto = oldLibraryBackup();
        BackupBO backupBO = backupBOWithHistory(multipleSchemas, dto);
        ByteArrayOutputStream received = new ByteArrayOutputStream();

        try (DiskFile file =
                SchemaThreadLocal.withSchema(schema, () -> backupBO.getDownloadFile(dto))) {
            file.copy(received);
        }

        assertArrayEquals(Files.readAllBytes(dto.getBackup().toPath()), received.toByteArray());
    }

    private BackupDTO oldLibraryBackup() throws IOException {
        BackupDTO dto = historyRow(1, "global", "gba");
        Path backup = tempDir.resolve("old.b5bz");

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(backup))) {
            zip.putNextEntry(new ZipEntry("backup.meta"));
            zip.write(new RestoreOperation(dto).toJSONString().getBytes());

            for (String name :
                    List.of(
                            "global.schema.b5b",
                            "global.data.b5b",
                            "gba.data.b5b",
                            "gba/1_a.pdf")) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(("content of " + name).getBytes());
            }
        }

        dto.setBackup(backup.toFile());
        return dto;
    }

    @Test
    void getLastBackup_onASingleLibraryInstallation_readsOnlyTheNewestRow() {
        BackupDTO newest = historyRow(2, "global", "single");
        BackupDAO backupDAO = mock(BackupDAO.class);
        when(backupDAO.list(1)).thenReturn(List.of(newest));
        when(backupDAO.list()).thenThrow(new DAOException(new SQLException("unreadable old row")));
        BackupBO backupBO = backupBOWithHistory(false);
        backupBO.setBackupDAO(backupDAO);

        assertEquals(newest, SchemaThreadLocal.withSchema("single", backupBO::getLastBackup));
    }

    @Test
    void getDownloadFile_whenTheRowPointsToAnotherLibrarysFile_treatsItAsMissing()
            throws Exception {
        BackupDTO row = historyRow(1, "bckv");
        row.setBackup(oldLibraryBackup().getBackup());

        DiskFile file =
                SchemaThreadLocal.withSchema(
                        "bckv", () -> backupBOWithHistory(true, row).getDownloadFile(row));

        assertFalse(file.exists());
    }

    @ParameterizedTest
    @CsvSource({"true, gba", "true, global", "false, single"})
    void getDownloadFile_whenTheRowPointsToSomethingElse_fails(
            boolean multipleSchemas, String schema) throws Exception {
        BackupDTO row = historyRow(1, schema);
        row.setBackup(Files.writeString(tempDir.resolve("other.txt"), "not a backup").toFile());
        BackupBO backupBO = backupBOWithHistory(multipleSchemas, row);

        SchemaThreadLocal.withSchema(
                schema,
                () -> {
                    assertThrows(IOException.class, () -> backupBO.getDownloadFile(row));
                });
    }

    @Test
    void getDownloadFile_whenTheRowOmitsTheGlobalSchema_stillLeavesItOut() throws Exception {
        BackupDTO row = historyRow(1, "gba");
        row.setBackup(oldLibraryBackup().getBackup());
        BackupBO backupBO = backupBOWithHistory(true, row);
        Path received = tempDir.resolve("received.zip");

        try (DiskFile file =
                        SchemaThreadLocal.withSchema("gba", () -> backupBO.getDownloadFile(row));
                OutputStream out = Files.newOutputStream(received)) {
            file.copy(out);
        }

        try (ZipFile zip = new ZipFile(received.toFile())) {
            assertNull(zip.getEntry("global.data.b5b"));
        }
    }
}
