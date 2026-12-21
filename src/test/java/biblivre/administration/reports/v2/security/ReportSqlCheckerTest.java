package biblivre.administration.reports.v2.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.administration.reports.v2.exception.ReportException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReportSqlCheckerTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SELECT id, created FROM biblio_records WHERE created IS NOT NULL ORDER BY id",
                "SELECT r.id, h.accession_number FROM biblio_records r"
                        + " JOIN biblio_holdings h ON h.record_id = r.id WHERE r.id = ?",
                "SELECT count(*), max(created), string_agg(name, ', ' ORDER BY name)"
                        + " FROM users GROUP BY type HAVING count(*) > 1",
                "SELECT name, row_number() OVER (PARTITION BY type ORDER BY name),"
                        + " count(*) FILTER (WHERE status = 'active') OVER () FROM users",
                "WITH recent AS (SELECT * FROM lendings WHERE created > now() - interval '30 days')"
                        + " SELECT count(*) FROM recent",
                "WITH c(a, b) AS (SELECT 1, 2) SELECT a + b FROM c",
                "SELECT * FROM (VALUES (1, 'a'), (2, 'b')) AS v(n, s)",
                "SELECT to_char(created, 'DD/MM/YYYY'), date_trunc('month', created),"
                        + " extract(year FROM created), cast(id AS varchar(10)), id::numeric(10, 2)"
                        + " FROM lendings",
                "SELECT coalesce(lower(trim(name)), '-'), substring(name FROM 1 FOR 3),"
                        + " position('a' IN name), upper(\"name\") FROM users",
                "SELECT id FROM users u WHERE EXISTS (SELECT 1 FROM lendings l WHERE l.user_id ="
                        + " u.id) AND u.id IN (SELECT user_id FROM reservations)"
                        + " ORDER BY (SELECT max(created) FROM lendings WHERE user_id = u.id)",
                "SELECT CASE WHEN id > 10 THEN 'big' ELSE 'small' END FROM users"
                        + " UNION ALL SELECT 'x'",
                "SELECT 'it''s', \"select\" FROM users -- a comment\n",
                "SELECT /* a comment */ id FROM users",
                "SELECT d::date FROM generate_series(now(), now() + interval '1 week', interval '1"
                        + " day') AS g(d)",
            })
    void acceptsQueriesOnTheLibrarysOwnTables(String sql) {
        assertDoesNotThrow(() -> ReportSqlChecker.check(sql));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // Other schemas, however they are written or wherever the reference hides.
                "SELECT * FROM other_library.users",
                "SELECT * FROM \"other_library\".\"users\"",
                "SELECT * FROM global.users",
                "SELECT * FROM biblivre.other_library.users",
                "SELECT * FROM ONLY other_library.users",
                "SELECT other_library.users.name FROM users",
                "SELECT (SELECT count(*) FROM other_library.users)",
                "SELECT id FROM users ORDER BY (SELECT max(id) FROM other_library.users)",
                "SELECT id FROM users WHERE id IN (SELECT id FROM other_library.users)",
                "SELECT id FROM users WHERE id = ANY (SELECT id FROM other_library.users)",
                "SELECT id FROM users JOIN LATERAL (SELECT * FROM other_library.users) x ON true",
                "WITH x AS (SELECT * FROM other_library.users) SELECT * FROM x",
                "SELECT id FROM users UNION SELECT id FROM other_library.users",
                "SELECT ARRAY(SELECT name FROM other_library.users)",
                "SELECT CASE WHEN EXISTS (SELECT 1 FROM other_library.users) THEN 1 END",
                // Secrets and system catalogs.
                "SELECT login, password FROM logins",
                "SELECT * FROM \"logins\"",
                "SELECT rolname, rolpassword FROM pg_authid",
                "SELECT query FROM pg_stat_activity",
                "SELECT * FROM information_schema.tables",
                "SELECT * FROM pg_catalog.pg_tables",
                // Functions that run SQL, read files or change settings.
                "SELECT query_to_xml('SELECT * FROM other_library.users', true, false, '')",
                "SELECT * FROM query_to_xml('SELECT 1', true, false, '') q",
                "SELECT \"query_to_xml\"('SELECT 1', true, false, '')",
                "SELECT QUERY_TO_XML ('SELECT 1', true, false, '')",
                "SELECT query_to_xml /* hidden */ ('SELECT 1', true, false, '')",
                "SELECT set_config('search_path', 'other_library', true)",
                "SELECT set_config('role', 'postgres', true)",
                "SELECT current_setting('search_path')",
                "SELECT pg_read_file('/etc/passwd')",
                "SELECT lo_import('/etc/passwd')",
                "SELECT dblink('host=x', 'SELECT 1')",
                "SELECT pg_sleep(100)",
                "SELECT pg_catalog.lower(name) FROM users",
                "SELECT nextval('users_id_seq')",
                "SELECT count(*) OVER (), xpath('/a', '<a/>') FROM users",
                "SELECT name AS query_to_xml, query_to_xml('SELECT 1', true, false, '') FROM users",
                // Statements that are not plain reads.
                "WITH d AS (DELETE FROM users RETURNING id) SELECT * FROM d",
                "SELECT * INTO copied FROM users",
                "SELECT * FROM users FOR UPDATE",
                // Syntax on which another parser could disagree with PostgreSQL.
                "SELECT 'a\\' , (SELECT name FROM other_library.users), '' FROM users",
                "SELECT E'\\'' FROM users",
                "SELECT U&\"\\0071uery_to_xml\"('SELECT 1', true, false, '')",
                "SELECT $$text$$",
                "SELECT $1",
                "SELECT /* outer /* inner */ id FROM other_library.users */ 1",
                "SELECT 'unterminated",
                "SELECT ((((",
                "SELECT (1))",
                "SELECT ((((((((((((((1))))))))))))))",
            })
    void refusesQueriesThatReachBeyondTheLibrary(String sql) {
        assertThrows(ReportException.class, () -> ReportSqlChecker.check(sql));
    }

    @Test
    void refusesPathologicalNestingQuickly() {
        long start = System.nanoTime();

        assertThrows(
                ReportException.class,
                () -> ReportSqlChecker.check("SELECT " + "(SELECT ".repeat(40) + "1"));

        assertTrue(System.nanoTime() - start < 1_000_000_000L, "took longer than a second");
    }
}
