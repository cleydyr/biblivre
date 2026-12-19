package biblivre.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresIdentifiersTest {

    @ParameterizedTest
    @ValueSource(strings = {"global", "single", "public", "mylibrary", "Orphan_User_Types", "2lib"})
    void quotesValidSchemaNames(String schema) {
        assertTrue(PostgresIdentifiers.isSafeIdentifier(schema));
        assertEquals('"' + schema + '"', PostgresIdentifiers.quote(schema));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "foo'; DROP TABLE users; --",
                "foo\"; DROP TABLE users; --",
                "foo;bar",
                "foo bar",
                "foo-bar",
                "foo.bar",
                "",
                " "
            })
    void rejectsDangerousOrInvalidIdentifiers(String schema) {
        assertFalse(PostgresIdentifiers.isSafeIdentifier(schema));
        assertThrows(IllegalArgumentException.class, () -> PostgresIdentifiers.quote(schema));
    }

    @Test
    void rejectsNullIdentifier() {
        assertFalse(PostgresIdentifiers.isSafeIdentifier(null));
        assertThrows(IllegalArgumentException.class, () -> PostgresIdentifiers.quote(null));
    }

    @Test
    void quoteDoesNotLeaveRawSpecialCharactersUnquoted() {
        for (String schema : List.of("global", "single", "MyLibrary")) {
            String quoted = PostgresIdentifiers.quote(schema);

            assertTrue(quoted.startsWith("\""));
            assertTrue(quoted.endsWith("\""));
            assertEquals(schema, quoted.substring(1, quoted.length() - 1));
        }
    }
}
