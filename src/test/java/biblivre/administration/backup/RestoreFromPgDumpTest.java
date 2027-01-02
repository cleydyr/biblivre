package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.SchemaAwareDatasourceDecorator;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.backup.exception.RestoreException;
import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import biblivre.administration.setup.State;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.Updates;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Restores real {@code pg_dump} files of a fully updated database into an empty one. An update that
 * brings a kind of statement {@link BackupStatementChecker} doesn't know fails here.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class RestoreFromPgDumpTest extends AbstractContainerDatabaseTest {
    private static final String TARGET_DATABASE = "restore_from_pg_dump";

    @TempDir Path tempDir;

    @Autowired private Updates updates;

    @Autowired private DataSource source;

    private DataSource target;

    private RestoreService restoreService;

    @BeforeEach
    void createTargetDatabase() throws Exception {
        updates.globalUpdate();
        updates.schemaUpdate("single");

        execute(source, "DROP DATABASE IF EXISTS " + TARGET_DATABASE);
        execute(source, "CREATE DATABASE " + TARGET_DATABASE);

        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setServerNames(new String[] {postgreSQLContainer.getHost()});
        dataSource.setPortNumbers(new int[] {postgreSQLContainer.getFirstMappedPort()});
        dataSource.setDatabaseName(TARGET_DATABASE);
        dataSource.setUser(postgreSQLContainer.getUsername());
        dataSource.setPassword(postgreSQLContainer.getPassword());

        execute(dataSource, "CREATE EXTENSION vector WITH SCHEMA public");

        target = new SchemaAwareDatasourceDecorator(dataSource);

        restoreService = new RestoreService();
        restoreService.setDataSource(target);

        State.start();
    }

    @AfterEach
    void dropTargetDatabase() throws Exception {
        SchemaThreadLocal.remove();
        execute(source, "DROP DATABASE IF EXISTS " + TARGET_DATABASE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"single", "global"})
    void processRestore_restoresEverythingPgDumpWrote(String schema) throws Exception {
        restore(dump(schema, "--schema-only"), schema);
        restore(dump(schema, "--data-only"), schema);

        Map<String, String> expected = contents(source, schema);

        assertFalse(expected.isEmpty());
        assertEquals(expected, contents(target, schema));
    }

    @Test
    void processRestore_ofATamperedDump_doesNotTouchAnotherLibrary() throws Exception {
        execute(target, "CREATE SCHEMA other; CREATE TABLE other.logins (id integer)");

        Path dump = dump("single", "--schema-only");
        Files.writeString(dump, Files.readString(dump) + "\nDROP SCHEMA other CASCADE;\n");

        assertThrows(RestoreStatementRefusedException.class, () -> restore(dump, "single"));

        assertTrue(contents(target, "other").containsKey("table logins"));
    }

    /** Before version 10.3, {@code pg_dump} left the schema out of the names. */
    @Test
    void processGlobalRestore_ofAnOldDump_findsTheTablesOfTheSchemaFile() throws Exception {
        Files.writeString(
                tempDir.resolve("global.schema.b5b"),
                """
                CREATE SCHEMA global;
                SET search_path = global, pg_catalog;
                CREATE TABLE versions (
                    installed_versions character varying NOT NULL
                );
                """);
        Files.writeString(
                tempDir.resolve("global.data.b5b"),
                """
                SET search_path = global, pg_catalog;
                COPY versions (installed_versions) FROM stdin;
                4.0.0
                \\.
                """);

        SchemaThreadLocal.setSchema("global");
        restoreService.processGlobalRestore(tempDir.toFile(), "b5b");

        assertEquals("4.0.0", query("SELECT installed_versions FROM global.versions"));
    }

    @Test
    void inTransaction_whenAChangeFails_undoesThePreviousOnes() throws Exception {
        execute(target, "CREATE SCHEMA first");

        AtomicBoolean renamed = new AtomicBoolean();

        assertThrows(
                RestoreException.class,
                () ->
                        restoreService.inTransaction(
                                () -> {
                                    restoreService.processSchemaRenames(Map.of("first", "second"));
                                    renamed.set(true);
                                    restoreService.addSchemaToSchemaTable("second", "a\0");
                                }));

        assertTrue(renamed.get());
        assertEquals(
                "first", query("SELECT nspname FROM pg_namespace WHERE nspname ~ 'first|sec'"));
    }

    /** Without a schema, the name of a system table means the system table. */
    @Test
    void processRestore_ofDataForASystemTable_isRefused() throws Exception {
        Path dump = dump("single", "--schema-only");
        Files.writeString(
                dump,
                Files.readString(dump)
                        + "\nCOPY pg_authid (oid, rolname, rolsuper, rolinherit, rolcreaterole,"
                        + " rolcreatedb, rolcanlogin, rolreplication, rolbypassrls, rolconnlimit)"
                        + " FROM stdin;\n99999\tintruder\tt\tt\tt\tt\tt\tt\tt\t-1\n\\.\n");

        try {
            assertThrows(RestoreStatementRefusedException.class, () -> restore(dump, "single"));
            assertEquals("0", query("SELECT count(*) FROM pg_roles WHERE rolname = 'intruder'"));
        } finally {
            execute(target, "DELETE FROM pg_authid WHERE rolname = 'intruder'");
        }
    }

    private void restore(Path dump, String schema) throws Exception {
        SchemaThreadLocal.setSchema(schema);

        try {
            restoreService.processRestore(dump.toFile(), schema);
        } finally {
            SchemaThreadLocal.remove();
        }
    }

    private Path dump(String schema, String content) throws Exception {
        ExecResult result =
                postgreSQLContainer.execInContainer(
                        "pg_dump",
                        "-U",
                        postgreSQLContainer.getUsername(),
                        "-n",
                        schema,
                        content,
                        postgreSQLContainer.getDatabaseName());

        assertEquals(0, result.getExitCode(), result.getStderr());

        return Files.writeString(tempDir.resolve(schema + content + ".b5b"), result.getStdout());
    }

    /** Every table with its row count, and every column, index and constraint of a schema. */
    private static Map<String, String> contents(DataSource dataSource, String schema)
            throws SQLException {
        Map<String, String> contents = new TreeMap<>();
        String inSchema = " = '" + schema + "'";

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            // Names in definitions are shown with their schema only outside the search path.
            connection.setAutoCommit(false);
            statement.execute("SET LOCAL search_path = ''");

            for (String sql :
                    new String[] {
                        "SELECT 'table ' || table_name, (xpath('/row/c/text()', query_to_xml("
                                + "format('SELECT count(*) AS c FROM %I.%I', table_schema,"
                                + " table_name), false, true, '')))[1]::text"
                                + " FROM information_schema.tables WHERE table_schema"
                                + inSchema,
                        "SELECT 'column ' || table_name || '.' || column_name, concat_ws(' ',"
                                + " udt_name, character_maximum_length, is_nullable, column_default)"
                                + " FROM information_schema.columns WHERE table_schema"
                                + inSchema,
                        "SELECT 'index ' || indexname, indexdef FROM pg_indexes WHERE schemaname"
                                + inSchema,
                        "SELECT 'constraint ' || conrelid::regclass || ' ' || conname,"
                                + " pg_get_constraintdef(oid) FROM pg_constraint"
                                + " WHERE conrelid <> 0 AND connamespace::regnamespace::text"
                                + inSchema,
                        "SELECT 'sequence ' || sequencename, (xpath('/row/v/text()', query_to_xml("
                                + "format('SELECT last_value || '' '' || is_called AS v FROM %I.%I',"
                                + " schemaname, sequencename), false, true, '')))[1]::text"
                                + " FROM pg_sequences WHERE schemaname"
                                + inSchema
                    }) {
                try (ResultSet rs = statement.executeQuery(sql)) {
                    while (rs.next()) {
                        contents.put(rs.getString(1), rs.getString(2));
                    }
                }
            }

            connection.rollback();
            connection.setAutoCommit(true);
        }

        return contents;
    }

    private static void execute(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Test
    void processSchemaRestores_keepsNoMediaLocationFromTheBackup() throws Exception {
        Files.move(dump("single", "--schema-only"), tempDir.resolve("single.schema.b5b"));
        Files.writeString(
                tempDir.resolve("single.media.b5b"),
                """
                COPY single.digital_media (id, name, blob, storage_key, size) FROM stdin;
                1\tphoto.jpg\t4711\tother/key\t1
                \\.
                """);
        Files.writeString(
                tempDir.resolve("single.data.b5b"),
                """
                COPY single.digital_media_pending_upload (id, storage_key, name, content_type, size, expires_at) FROM stdin;
                00000000-0000-0000-0000-000000000001\tother/key\tx\ttext/plain\t1\t2030-01-01 00:00:00
                \\.
                """);

        SchemaThreadLocal.setSchema("single");
        restoreService.processSchemaRestores(tempDir.toFile(), "b5b", "single", "single");

        assertEquals("1", query("SELECT count(*) FROM single.digital_media"));
        assertEquals("0", query("SELECT count(blob) + count(storage_key) FROM digital_media"));
        assertEquals("0", query("SELECT count(*) FROM single.digital_media_pending_upload"));
    }

    private String query(String sql) throws SQLException {
        try (Connection connection = target.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs = statement.executeQuery(sql)) {
            rs.next();

            return rs.getString(1);
        }
    }
}
