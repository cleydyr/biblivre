package biblivre.administration.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.administration.backup.BackupBO;
import biblivre.administration.backup.BackupScope;
import biblivre.administration.backup.BackupType;
import biblivre.administration.backup.RestoreBO;
import biblivre.administration.backup.RestoreOperation;
import biblivre.administration.backup.exception.RestoreException;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.file.MemoryFile;
import java.io.File;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.tuple.Pair;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SetupHandlerTest {

    @TempDir Path tempDir;

    private Handler handler;
    private RestoreBO restoreBO;

    @BeforeEach
    void setUp() {
        restoreBO = mock(RestoreBO.class);
        handler = new Handler();
        handler.setRestoreBO(restoreBO);

        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());
    }

    @AfterEach
    void tearDown() {
        HandlerContextThreadLocal.remove();
        SchemaThreadLocal.remove();
    }

    @Test
    void listRestores_returnsEveryBackupAsAnArray() throws Exception {
        when(restoreBO.list())
                .thenReturn(
                        List.of(restoreOperation("newest.b5bz"), restoreOperation("older.b5bz")));

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        JSONArray restores = handler.getJson().getJSONArray("restores");
        assertEquals(2, restores.length());
        assertEquals("newest.b5bz", restores.getJSONObject(0).getString("file"));
        assertEquals("older.b5bz", restores.getJSONObject(1).getString("file"));
    }

    @Test
    void listRestores_whenNoBackupsExist_omitsRestores() throws Exception {
        when(restoreBO.list()).thenReturn(List.of());

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        assertFalse(handler.getJson().has("restores"));
    }

    @Test
    void listRestores_whenListingFails_reportsFailure() throws Exception {
        when(restoreBO.list()).thenThrow(new RestoreException("unreadable backup folder"));

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertFalse(handler.getJson().has("restores"));
    }

    @Test
    void resolveRestoreSchemas_multiLibraryBackupOnSingleLibraryInstall_restoresEveryLibrary() {
        RestoreOperation operation = multiLibraryBackup();

        Map<String, String> restoreSchemas =
                Handler.resolveRestoreSchemas(
                        BackupScope.SINGLE_SCHEMA, operation, null, "single", "partial", null);

        assertEquals(
                Map.of("global", "global", "single", "single", "gba", "gba", "bckv", "bckv"),
                restoreSchemas);
        assertTrue(operation.isPurgeAll());
    }

    @Test
    void resolveRestoreSchemas_singleLibraryBackupOnSingleLibraryInstall_restoresIntoCurrent() {
        RestoreOperation operation = new RestoreOperation();
        operation.setBackupScope(BackupScope.SINGLE_SCHEMA);
        operation.setSchemas(
                Map.of("global", Pair.of("G", "g"), "mylib", Pair.of("My library", "sub")));

        Map<String, String> restoreSchemas =
                Handler.resolveRestoreSchemas(
                        BackupScope.SINGLE_SCHEMA, operation, null, "single", "partial", null);

        assertEquals(Map.of("global", "global", "mylib", "single"), restoreSchemas);
        assertFalse(operation.isPurgeAll());
    }

    @Test
    void resolveRestoreSchemas_selectedLibraryOnSingleLibraryInstall_restoresOnlyThatOne() {
        RestoreOperation operation = multiLibraryBackup();

        Map<String, String> restoreSchemas =
                Handler.resolveRestoreSchemas(
                        BackupScope.SINGLE_SCHEMA, operation, "gba", "single", "partial", null);

        assertEquals(Map.of("global", "global", "gba", "single"), restoreSchemas);
        assertFalse(operation.isPurgeAll());
    }

    @Test
    void resolveRestoreSchemas_completeRestoreFromGlobal_replacesAllLibraries() {
        RestoreOperation operation = multiLibraryBackup();

        Map<String, String> restoreSchemas =
                Handler.resolveRestoreSchemas(
                        BackupScope.MULTI_SCHEMA, operation, null, "global", "complete", null);

        assertEquals(
                Map.of("global", "global", "single", "single", "gba", "gba", "bckv", "bckv"),
                restoreSchemas);
        assertTrue(operation.isPurgeAll());
    }

    @Test
    void resolveRestoreSchemas_partialRestoreFromGlobal_usesTheChosenMapping() {
        RestoreOperation operation = multiLibraryBackup();

        Map<String, String> restoreSchemas =
                Handler.resolveRestoreSchemas(
                        BackupScope.MULTI_SCHEMA,
                        operation,
                        null,
                        "global",
                        "partial",
                        "gba:gba,bckv:bckv2");

        assertEquals(Map.of("gba", "gba", "bckv", "bckv2"), restoreSchemas);
        assertFalse(operation.isPurgeAll());
    }

    private static RestoreOperation multiLibraryBackup() {
        RestoreOperation operation = new RestoreOperation();
        operation.setBackupScope(BackupScope.MULTI_SCHEMA);
        operation.setSchemas(
                Map.of(
                        "global", Pair.of("Biblivre V", "sub"),
                        "single", Pair.of("Biblivre V", "sub"),
                        "gba", Pair.of("Biblivre V", "sub"),
                        "bckv", Pair.of("Biblivre V", "sub")));
        return operation;
    }

    private static RestoreOperation restoreOperation(String fileName) {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setType(BackupType.FULL);
        restoreOperation.setBackupScope(BackupScope.SINGLE_SCHEMA);
        restoreOperation.setBackup(new File(fileName));
        return restoreOperation;
    }

    @Test
    void restore_ofAnotherLibrarysBackup_isRefusedBeforeAnythingIsRestored() throws Exception {
        writeBackup("bckv.b5bz", "full", "bckv");
        RecordingRestoreBO recorder = useBackupFolder();

        handler.restore(restoreRequest("bckv.b5bz", null), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertNull(recorder.restored);
    }

    @Test
    void restore_ofTheLibrarysOwnBackup_restoresIntoIt() throws Exception {
        writeBackup("gba.b5bz", "full", "gba");
        RecordingRestoreBO recorder = useBackupFolder();

        handler.restore(restoreRequest("gba.b5bz", null), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        assertEquals(Map.of("gba", "gba"), recorder.restored.getRestoreSchemas());
    }

    @Test
    void restore_ofAnUploadTakenUnderAnotherName_restoresIntoTheUploadingLibrary()
            throws Exception {
        RecordingRestoreBO recorder = useBackupFolder();
        String filename = recorder.newUploadFile("b5bz").getName();
        writeBackup(filename, "full", "oldname");

        handler.restore(restoreRequest(filename, null), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        assertEquals(Map.of("oldname", "gba"), recorder.restored.getRestoreSchemas());
    }

    @Test
    void restore_withAnotherLibrarysMediaBackup_isRefused() throws Exception {
        writeBackup("gba.b5bz", "exclude_digital_media", "gba");
        writeBackup("gba-full.b5bz", "full", "gba");
        writeBackup("bckv-media.b5bz", "digital_media_only", "bckv");
        RecordingRestoreBO recorder = useBackupFolder();

        // The media file is looked up at different points depending on the main backup's type.
        for (String filename : List.of("gba.b5bz", "gba-full.b5bz")) {
            HandlerContextThreadLocal.setHandlerContext(new HandlerContext());

            handler.restore(
                    restoreRequest(filename, "bckv-media.b5bz"), mock(ExtendedResponse.class));

            assertFalse(handler.getJson().getBoolean("success"), filename);
            assertNull(recorder.restored, filename);
        }
    }

    @Test
    void restore_withTheLibrarysOwnMediaBackup_usesIt() throws Exception {
        writeBackup("gba.b5bz", "exclude_digital_media", "gba");
        writeBackup("gba-media.b5bz", "digital_media_only", "gba");
        RecordingRestoreBO recorder = useBackupFolder();

        handler.restore(restoreRequest("gba.b5bz", "gba-media.b5bz"), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        assertEquals("gba-media.b5bz", recorder.restoredMedia.getBackup().getName());
    }

    /** Multiple libraries enabled, request made from library {@code gba}. */
    private RecordingRestoreBO useBackupFolder() {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.isMultipleSchemasEnabled()).thenReturn(true);

        BackupBO backupBO =
                new BackupBO() {
                    @Override
                    public File getServerBackupDestination() {
                        return tempDir.toFile();
                    }
                };
        backupBO.setConfigurationBO(configurationBO);

        RecordingRestoreBO recorder = new RecordingRestoreBO();
        recorder.setBackupBO(backupBO);

        handler.setRestoreBO(recorder);
        handler.setBackupBO(backupBO);
        handler.setConfigurationBO(configurationBO);
        SchemaThreadLocal.setSchema("gba");
        return recorder;
    }

    private static ExtendedRequest restoreRequest(String filename, String mediaFilename) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getString("filename")).thenReturn(filename);
        when(request.getString("mediaFileBackup")).thenReturn(mediaFilename);
        when(request.getString("type", "partial")).thenReturn("partial");
        when(request.getLocalizedText(anyString())).thenReturn("text");
        return request;
    }

    private void writeBackup(String filename, String type, String... libraries) throws Exception {
        JSONObject title = new JSONObject(Map.of("left", "Library", "right", ""));
        JSONObject schemas = new JSONObject().put("global", title);

        for (String library : libraries) {
            schemas.put(library, title);
        }

        JSONObject metadata =
                new JSONObject()
                        .put("schemas", schemas)
                        .put("type", type)
                        .put("backup_scope", "single_schema_from_multi_schema");

        try (ZipOutputStream zip =
                new ZipOutputStream(Files.newOutputStream(tempDir.resolve(filename)))) {
            zip.putNextEntry(new ZipEntry("backup.meta"));
            zip.write(metadata.toString().getBytes());
            zip.closeEntry();
        }
    }

    private static final class RecordingRestoreBO extends RestoreBO {
        private RestoreOperation restored;
        private RestoreOperation restoredMedia;

        @Override
        public boolean restore(RestoreOperation operation, RestoreOperation mediaOperation) {
            restored = operation;
            restoredMedia = mediaOperation;
            return true;
        }
    }

    @Test
    void uploadBiblivre4_storesTheBackupUnderTheUploadingLibrary() throws Exception {
        RecordingRestoreBO recorder = useBackupFolder();
        writeBackup("source.zip", "full", "oldname");

        handler.uploadBiblivre4(uploadRequest("source.zip"), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        String filename = handler.getJson().getString("file");
        assertTrue(filename.startsWith("upload-gba-"), filename);
        assertEquals(1, recorder.list().size());

        SchemaThreadLocal.setSchema("oldname");
        assertEquals(List.of(), recorder.list());
    }

    @Test
    void uploadBiblivre4_ofSeveralLibraries_isRefusedForALibraryAndNotKept() throws Exception {
        useBackupFolder();
        writeBackup("source.zip", "full", "gba", "oldname");

        handler.uploadBiblivre4(uploadRequest("source.zip"), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertEquals(
                "administration.maintenance.backup.error.multiple_libraries_in_upload",
                handler.getMessage().getText());
        assertEquals(List.of("source.zip"), filesInBackupFolder());
    }

    @Test
    void uploadBiblivre4_ofSeveralLibraries_isAcceptedForTheGlobalAdministration()
            throws Exception {
        useBackupFolder();
        SchemaThreadLocal.setSchema("global");
        writeBackup("source.zip", "full", "gba", "oldname");

        handler.uploadBiblivre4(uploadRequest("source.zip"), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
    }

    @Test
    void uploadBiblivre4_ofAnUnreadableFile_isNotKept() throws Exception {
        useBackupFolder();
        Files.writeString(tempDir.resolve("source.zip"), "not a zip");

        handler.uploadBiblivre4(uploadRequest("source.zip"), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertEquals(List.of("source.zip"), filesInBackupFolder());
    }

    @Test
    void restore_ofAnUploadOfSeveralLibraries_isRefusedForALibrary() throws Exception {
        RecordingRestoreBO recorder = useBackupFolder();
        String filename = recorder.newUploadFile("b5bz").getName();
        writeBackup(filename, "full", "gba", "oldname");

        handler.restore(restoreRequest(filename, null), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertNull(recorder.restored);
    }

    private ExtendedRequest uploadRequest(String source) throws Exception {
        MemoryFile upload = mock(MemoryFile.class);
        when(upload.getName()).thenReturn("My backup.b5bz");
        doAnswer(
                        invocation ->
                                Files.copy(
                                        tempDir.resolve(source),
                                        invocation.<OutputStream>getArgument(0)))
                .when(upload)
                .copy(any(OutputStream.class));
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getFile("biblivre4backup")).thenReturn(upload);
        return request;
    }

    private List<String> filesInBackupFolder() throws Exception {
        try (Stream<Path> files = Files.list(tempDir)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }

    @Test
    void uploadBiblivre4_ofABackupThatCannotBeRestored_isRefusedAndNotKept() throws Exception {
        useBackupFolder();
        JSONObject metadata =
                new JSONObject()
                        .put("schemas", new JSONObject())
                        .put("type", "full")
                        .put("backup_scope", "single_schema")
                        .put("created", "yesterday");
        try (ZipOutputStream zip =
                new ZipOutputStream(Files.newOutputStream(tempDir.resolve("source.zip")))) {
            zip.putNextEntry(new ZipEntry("backup.meta"));
            zip.write(metadata.toString().getBytes());
            zip.closeEntry();
        }

        handler.uploadBiblivre4(uploadRequest("source.zip"), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertEquals(List.of("source.zip"), filesInBackupFolder());
    }
}
