package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import biblivre.administration.backup.exception.RestoreException;
import biblivre.administration.setup.State;
import biblivre.core.Updates;
import biblivre.core.schemas.SchemaDAO;
import biblivre.login.InitialAdminPassword;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

    private static final class NoOpRestoreService extends RestoreService {
        @Override
        public void processSchemaRenames(Map<String, String> renames) {}

        @Override
        public void processSchemaRestores(
                File path, String extension, String schema, String targetSchema) {}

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
}
