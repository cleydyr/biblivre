package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.administration.setup.State;
import biblivre.digitalmedia.DigitalMediaDAO;
import biblivre.digitalmedia.StorageLocation;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

class RestoreServiceTest {

    @TempDir Path tempDir;

    @Test
    void setDigitalMediaDAO_isAutowired() throws Exception {
        Method setter = RestoreService.class.getMethod("setDigitalMediaDAO", DigitalMediaDAO.class);

        assertNotNull(
                setter.getAnnotation(Autowired.class),
                "DigitalMediaDAO must be Spring-injected for media restore during backup restore");
    }

    @Test
    void processRestore_skipsPsqlRestrictMetaCommandsAndExecutesFollowingSql() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);

        Path dump = tempDir.resolve("single.schema.b5b");
        Files.writeString(
                dump,
                """
                -- PostgreSQL database dump
                --

                \\restrict Dpg1CK9sasGyNv4DJoJAVOrQ7NnPCsVnFuYfKOlq9UVNnBQ9DWnYhnnxt8dbmhg

                SET statement_timeout = 0;

                --
                -- PostgreSQL database dump complete
                --

                \\unrestrict Dpg1CK9sasGyNv4DJoJAVOrQ7NnPCsVnFuYfKOlq9UVNnBQ9DWnYhnnxt8dbmhg
                """);

        State.start();

        service.processRestore(dump.toFile(), "single");

        verify(statement).execute("SET statement_timeout = 0;");
        verify(statement, never()).execute(argThat(sql -> sql.startsWith("\\")));
    }

    @Test
    void processRestore_skipsOwnershipAndPrivilegeStatements() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);

        Path dump = tempDir.resolve("single.schema.b5b");
        Files.writeString(
                dump,
                """
                CREATE SCHEMA single;

                ALTER SCHEMA single OWNER TO pguser;

                CREATE TABLE single.users (
                    id integer NOT NULL
                );

                ALTER TABLE single.users OWNER TO pguser;

                ALTER TABLE ONLY single.users
                    ADD CONSTRAINT pk_users PRIMARY KEY (id);

                REVOKE ALL ON SCHEMA single FROM PUBLIC;

                GRANT ALL ON SCHEMA single TO pguser;

                ALTER DEFAULT PRIVILEGES FOR ROLE pguser IN SCHEMA single GRANT ALL ON TABLES TO pguser;
                """);

        State.start();

        service.processRestore(dump.toFile(), "single");

        verify(statement).execute("CREATE SCHEMA single;");
        verify(statement).execute(contains("CREATE TABLE single.users"));
        verify(statement).execute(contains("ADD CONSTRAINT pk_users"));
        verify(statement, never()).execute(contains("pguser"));
        verify(statement, never()).execute(contains("REVOKE"));
    }

    @Test
    void isOwnershipOrPrivilegeRelated_matchesOnlyOwnershipAndGrants() {
        assertTrue(RestoreService.isOwnershipOrPrivilegeRelated("ALTER SCHEMA s OWNER TO pguser;"));
        assertTrue(
                RestoreService.isOwnershipOrPrivilegeRelated(
                        "ALTER SEQUENCE s.seq OWNER TO \"Some Role\";"));
        assertTrue(RestoreService.isOwnershipOrPrivilegeRelated("GRANT SELECT ON s.t TO r;"));
        assertTrue(RestoreService.isOwnershipOrPrivilegeRelated("REVOKE ALL ON s.t FROM PUBLIC;"));

        assertFalse(
                RestoreService.isOwnershipOrPrivilegeRelated(
                        "ALTER SEQUENCE s.seq OWNED BY s.t.id;"));
        assertFalse(
                RestoreService.isOwnershipOrPrivilegeRelated(
                        "ALTER TABLE ONLY s.t ALTER COLUMN id SET DEFAULT 1;"));
        assertFalse(
                RestoreService.isOwnershipOrPrivilegeRelated(
                        "INSERT INTO s.t VALUES ('GRANT x');"));
    }

    @Test
    void processSchemaRestores_importsMediaFilesFromSchemaFolder() throws Exception {
        DigitalMediaDAO digitalMediaDAO = mock(DigitalMediaDAO.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(digitalMediaDAO.importFile(any(File.class), eq("single")))
                .thenReturn(StorageLocation.key("single/abc"));

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);
        service.setDigitalMediaDAO(digitalMediaDAO);

        Path schemaDir = Files.createDirectory(tempDir.resolve("single"));
        Files.writeString(schemaDir.resolve("123_photo.jpg"), "fake-media-content");

        State.start();

        assertDoesNotThrow(
                () -> service.processSchemaRestores(tempDir.toFile(), "b5b", "single", "single"));

        verify(digitalMediaDAO).importFile(any(File.class), eq("single"));
        verify(statement).execute(contains("ADD COLUMN IF NOT EXISTS storage_key"));
        verify(statement)
                .execute(
                        contains(
                                "UPDATE digital_media SET blob = NULL, storage_key = 'single/abc'"
                                        + " WHERE id = '123'"));
    }

    @Test
    void processSchemaRestores_keepsLargeObjectIdAsStorageKey() throws Exception {
        DigitalMediaDAO digitalMediaDAO = mock(DigitalMediaDAO.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(digitalMediaDAO.importFile(any(File.class), eq("single")))
                .thenReturn(StorageLocation.largeObject(42L));

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);
        service.setDigitalMediaDAO(digitalMediaDAO);

        Path schemaDir = Files.createDirectory(tempDir.resolve("single"));
        Files.writeString(schemaDir.resolve("123_photo.jpg"), "fake-media-content");

        State.start();

        service.processSchemaRestores(tempDir.toFile(), "b5b", "single", "single");

        verify(statement)
                .execute(
                        contains(
                                "UPDATE digital_media SET blob = '42', storage_key = '42'"
                                        + " WHERE id = '123'"));
    }

    @Test
    void processSchemaRestores_keysMediaUnderTheTargetLibrary() throws Exception {
        DigitalMediaDAO digitalMediaDAO = mock(DigitalMediaDAO.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(digitalMediaDAO.importFile(any(File.class), eq("renamed")))
                .thenReturn(StorageLocation.key("renamed/abc"));

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);
        service.setDigitalMediaDAO(digitalMediaDAO);

        Path schemaDir = Files.createDirectory(tempDir.resolve("single"));
        Files.writeString(schemaDir.resolve("123_photo.jpg"), "fake-media-content");

        State.start();

        service.processSchemaRestores(tempDir.toFile(), "b5b", "single", "renamed");

        // Data still loads under the backup's name; only the key uses the target library.
        verify(statement).execute(contains("SET search_path = \"single\""));
        verify(digitalMediaDAO).importFile(any(File.class), eq("renamed"));
        verify(statement)
                .execute(
                        contains(
                                "UPDATE digital_media SET blob = NULL, storage_key = 'renamed/abc'"
                                        + " WHERE id = '123'"));
    }

    @Test
    void dropSchemaIfExists_executesConditionalDrop() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);

        service.dropSchemaIfExists("single");

        verify(statement).execute(contains("DROP SCHEMA IF EXISTS \"single\" CASCADE"));
    }

    @Test
    void addSchemaToSchemaTable_passesTheTitleAsAParameter() throws Exception {
        String title = "x\\'); DROP SCHEMA other; --";
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(argThat(sql -> !sql.contains("DROP"))))
                .thenReturn(statement);

        RestoreService service = new RestoreService();
        service.setDataSource(dataSource);

        service.addSchemaToSchemaTable("single", title);

        verify(statement).setString(2, title);
        verify(statement).executeUpdate();
        verify(connection).commit();
    }
}
