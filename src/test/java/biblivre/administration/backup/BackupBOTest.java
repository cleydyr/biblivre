package biblivre.administration.backup;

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
import biblivre.core.utils.Constants;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaDTO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.apache.commons.lang3.tuple.Pair;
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
}
