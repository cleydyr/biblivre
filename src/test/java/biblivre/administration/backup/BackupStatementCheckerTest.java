package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import biblivre.administration.backup.BackupStatementChecker.Action;
import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BackupStatementCheckerTest {
    private final BackupStatementChecker checker = new BackupStatementChecker("gba");

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SET statement_timeout = 0;",
                "SET client_encoding = 'UTF8';",
                "SET default_tablespace = '';",
                "SET search_path = gba, pg_catalog;",
                "SELECT pg_catalog.set_config('search_path', '', false);",
                "SELECT pg_catalog.setval('gba.users_id_seq', 12, true);",
                "CREATE SCHEMA gba;",
                "CREATE SCHEMA \"gba\";",
                "CREATE TABLE gba.users ( id integer NOT NULL, name character varying(80) DEFAULT"
                        + " 'x''y'::character varying NOT NULL, \"user\" numeric(10,2) DEFAULT 0.00,"
                        + " created timestamp without time zone DEFAULT now() NOT NULL, embedding"
                        + " public.vector(1024), seq integer DEFAULT"
                        + " nextval('gba.\"Seq\"'::regclass) NOT NULL );",
                "CREATE TABLE gba.t ( status character varying(255), CONSTRAINT t_check CHECK"
                        + " (((status)::text = ANY ((ARRAY['A'::character varying, 'B'::character"
                        + " varying])::text[]))) );",
                "CREATE SEQUENCE gba.users_id_seq AS integer START WITH 1 INCREMENT BY 1 NO"
                        + " MINVALUE NO MAXVALUE CACHE 1;",
                "ALTER SEQUENCE gba.users_id_seq OWNED BY gba.users.id;",
                "ALTER TABLE ONLY gba.users ALTER COLUMN id SET DEFAULT"
                        + " nextval('gba.users_id_seq'::regclass);",
                "ALTER TABLE ONLY gba.users ADD CONSTRAINT \"PK_users\" PRIMARY KEY (id);",
                "ALTER TABLE ONLY gba.users ADD CONSTRAINT fk FOREIGN KEY (type) REFERENCES"
                        + " gba.users_types(id) ON UPDATE CASCADE ON DELETE SET NULL;",
                "CREATE UNIQUE INDEX ix ON gba.users USING btree (name varchar_pattern_ops, id DESC)"
                        + " WHERE (sent_at IS NULL);",
                "CREATE INDEX ix ON gba.s USING hnsw (embedding public.vector_cosine_ops);",
                "CREATE INDEX ix ON gba.users USING btree (lower((name)::text));",
            })
    void check_acceptsWhatPgDumpWrites(String statement) throws Exception {
        assertEquals(Action.EXECUTE, checker.check(statement));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // Other schemas
                "CREATE SCHEMA bckv;",
                "CREATE TABLE bckv.users ( id integer );",
                "CREATE TABLE \"GBA\".users ( id integer );",
                "COPY global.logins (id) FROM stdin;",
                // Without a schema, these may be in public or pg_catalog
                "COPY pg_authid (rolname) FROM stdin;",
                "SELECT pg_catalog.setval('users_id_seq', 1, false);",
                "ALTER TABLE ONLY pg_class ALTER COLUMN relname SET DEFAULT 'x';",
                "CREATE INDEX i ON spatial USING btree (a);",
                "ALTER SEQUENCE gba.s OWNED BY t.id;",
                "ALTER TABLE ONLY gba.t ADD CONSTRAINT fk FOREIGN KEY (a) REFERENCES t(a);",
                "ALTER TABLE ONLY gba.t ALTER COLUMN id SET DEFAULT nextval('s'::regclass);",
                "SET search_path = bckv, pg_catalog;",
                "SET search_path = gba, bckv;",
                "SELECT pg_catalog.setval('bckv.users_id_seq', 1, true);",
                "ALTER TABLE ONLY gba.t ADD CONSTRAINT fk FOREIGN KEY (a) REFERENCES bckv.t(a);",
                "ALTER SEQUENCE gba.s OWNED BY bckv.t.id;",
                "ALTER TABLE ONLY gba.t ALTER COLUMN id SET DEFAULT nextval('bckv.s'::regclass);",
                "ALTER TABLE ONLY gba.t ALTER COLUMN id SET DEFAULT"
                        + " nextval(('gba.s'::text)::regclass);",
                "select pg_catalog.lo_create('4242');",
                "SELECT  pg_catalog . lo_create('4242');",
                "SELECT pg_catalog.lo_CREATE('4242');",
                "SELECT pg_catalog.lo_OPEN('4242', 131072);",
                "SELECT pg_catalog.\"lo_open\"('4242', 131072);",
                "SELECT pg_catalog.lo_open ('4242', 131072);",
                "SELECT pg_catalog.lo_open(4242, 131072);",
                "SELECT pg_catalog.lo_create(4242);",
                "SELECT pg_catalog.lo_create();",
                // Other statements
                "DROP SCHEMA bckv CASCADE;",
                "DELETE FROM gba.users;",
                "INSERT INTO gba.users SELECT * FROM bckv.users;",
                "UPDATE bckv.logins SET password = '';",
                "CREATE TABLE gba.t AS SELECT * FROM bckv.logins;",
                "CREATE TABLE gba.t ( id integer ) INHERITS (bckv.users);",
                "CREATE TABLE gba.t ( LIKE bckv.users );",
                "CREATE VIEW gba.v AS SELECT * FROM bckv.logins;",
                "CREATE RULE r AS ON INSERT TO gba.t DO ALSO DELETE FROM bckv.t;",
                "CREATE EXTENSION dblink;",
                "ALTER ROLE biblivre SUPERUSER;",
                "ALTER TABLE gba.t SET SCHEMA bckv;",
                "DO $$ BEGIN DROP SCHEMA bckv CASCADE; END $$;",
                "CALL bckv.p();",
                "SELECT pg_catalog.pg_read_file('/etc/passwd');",
                "SELECT bckv.f();",
                "SET ROLE postgres;",
                "SET session_replication_role = replica;",
                "SET statement_timeout = 1;",
                "SET standard_conforming_strings = off;",
                // COPY that is not from the backup itself
                "COPY gba.t (a) FROM PROGRAM 'id';",
                "COPY gba.t (a) FROM '/etc/passwd';",
                "COPY gba.t (a) TO '/tmp/x';",
                "COPY (SELECT * FROM bckv.logins) TO stdout;",
                // Functions run for each restored row
                "CREATE TABLE gba.t ( a text DEFAULT pg_read_file('/etc/passwd') );",
                "CREATE TABLE gba.t ( a text DEFAULT (SELECT password FROM bckv.logins) );",
                "CREATE TABLE gba.t ( a text, CONSTRAINT c CHECK ((pg_sleep(9) IS NULL)) );",
                "CREATE TABLE gba.t ( a text, CONSTRAINT c CHECK ((\"pg_sleep\"(9) IS NULL)) );",
                "CREATE TABLE gba.t ( a text, CONSTRAINT c CHECK ((bckv.f(a) IS NULL)) );",
                "CREATE INDEX i ON gba.t USING btree (pg_read_file(a));",
                "CREATE INDEX i ON gba.t USING btree (a) WHERE (pg_sleep(9) IS NULL);",
                "CREATE TABLE gba.t ( a bckv.sometype );",
                // Clauses pg_dump does not write for these objects
                "COPY gba.t (a) FROM stdin WHERE (pg_sleep(9) IS NULL);",
                "COPY BINARY gba.t FROM stdin;",
                "COPY gba.t (a) FROM stdin WITH (FREEZE);",
                "CREATE TEMPORARY TABLE gba.t ( a text );",
                "CREATE TABLE gba.t ( a text ) TABLESPACE other;",
                "CREATE TABLE gba.t ( a text ) USING other;",
                "CREATE TABLE gba.t ( a text COLLATE bckv.c );",
                "CREATE TABLE gba.t ( a text, CHECK ((a OPERATOR(bckv.=) 'x')) );",
                "CREATE TABLE gba.t ( a text DEFAULT ('bckv.t'::regclass)::text );",
                "CREATE TABLE gba.t ( a text GENERATED ALWAYS AS (lower(a)) STORED );",
                "CREATE INDEX i ON gba.t USING btree (a bckv.x_ops);",
                "CREATE INDEX i ON gba.t USING btree (count(a) OVER ());",
                "ALTER TABLE gba.t ADD COLUMN b text;",
                "ALTER TABLE gba.t DISABLE ROW LEVEL SECURITY;",
                "SELECT pg_catalog.setval('gba.s', 1, true) FROM bckv.t;",
                "SELECT pg_catalog.setval('gba.s FROM stdin; --', 1, true);",
                "SELECT pg_catalog.setval('gba.s', pg_catalog.pg_sleep(9), true);",
                "SELECT pg_catalog.setval($$gba.s$$, 1, true);",
                "SET LOCAL lock_timeout = 0;",
                // Two statements in one, or text PostgreSQL may split differently
                "SET lock_timeout = 0; DROP SCHEMA bckv CASCADE;",
                "CREATE SCHEMA gba CREATE TABLE bckv.t ( a text );",
                "SET lock_timeout = 0 /* */;",
                "SET lock_timeout = 0 -- ;",
                "CREATE TABLE gba.t ( a text DEFAULT E'\\'; DROP SCHEMA bckv; --' );",
                "CREATE TABLE gba.t ( a text DEFAULT 'a\\' );",
                "CREATE TABLE gba.t ( a text DEFAULT U&'x' );",
                "SELECT pg_catalog.lo_open('1', 131072), pg_catalog.lo_unlink(2);",
                "SELECT pg_catalog.lo_open('1'); DROP SCHEMA bckv; --', 1);",
                "SET lock_timeout = 0",
                "",
            })
    void check_refusesAnythingElse(String statement) {
        assertThrows(RestoreStatementRefusedException.class, () -> checker.check(statement));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "CREATE FUNCTION gba.f() RETURNS trigger AS $$ BEGIN DROP SCHEMA bckv; END; $$;",
                "CREATE TRIGGER t AFTER DELETE ON gba.t FOR EACH ROW EXECUTE PROCEDURE gba.f();",
                "ALTER TABLE gba.t OWNER TO pguser;",
                "GRANT ALL ON SCHEMA gba TO pguser;",
                "COMMENT ON SCHEMA gba IS 'x';",
                "ALTER LARGE OBJECT 1 OWNER TO pguser;",
                "BEGIN;"
            })
    void check_skipsWhatTheRestoreDoesNotNeed(String statement) throws Exception {
        assertEquals(Action.SKIP, checker.check(statement));
    }

    @Test
    void check_tellsCopyAndLargeObjectsApart() throws Exception {
        assertEquals(Action.COPY, checker.check("COPY gba.t (a, \"user\") FROM stdin;"));
        assertEquals(Action.LARGE_OBJECT, checker.check("SELECT pg_catalog.lo_create('16401');"));
        assertEquals(
                Action.LARGE_OBJECT,
                checker.check("SELECT pg_catalog.lowrite(0, '\\x" + "ab".repeat(500_000) + "');"));
    }

    /** Without its schema, a new object would go to {@code public}, shared by all libraries. */
    @Test
    void check_acceptsUnqualifiedObjectsOnlyInTheSchemaItCreated() throws Exception {
        String statement = "CREATE TABLE users ( id integer );";

        assertThrows(RestoreStatementRefusedException.class, () -> checker.check(statement));

        checker.check("CREATE SCHEMA gba;");

        assertEquals(Action.EXECUTE, checker.check(statement));
        assertEquals(Action.COPY, checker.check("COPY users (id) FROM stdin;"));
        assertThrows(
                RestoreStatementRefusedException.class,
                () -> checker.check("COPY other (id) FROM stdin;"));
    }

    @Test
    void check_refusesMalformedTextQuickly() {
        String spaces = " ".repeat(1_000_000);
        String parentheses = "(".repeat(200_000);
        String quotes = "''".repeat(200_000);

        assertTimeoutPreemptively(
                Duration.ofSeconds(20),
                () -> {
                    for (String value :
                            new String[] {"'" + spaces + "@", parentheses, "'" + quotes + "@"}) {
                        String statement = "CREATE TABLE gba.t ( a text DEFAULT " + value + " );";

                        assertThrows(
                                RestoreStatementRefusedException.class,
                                () -> checker.check(statement));
                    }
                });
    }
}
