package biblivre.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SchemaThreadLocalTest {

    @BeforeEach
    @AfterEach
    void unbind() {
        SchemaThreadLocal.remove();
    }

    @Test
    void isCurrentSchema_matchesOnlyTheBoundSchema() {
        SchemaThreadLocal.setSchema("single");

        assertTrue(SchemaThreadLocal.isCurrentSchema("single"));
        assertFalse(SchemaThreadLocal.isCurrentSchema("another_library"));
        assertFalse(SchemaThreadLocal.isCurrentSchema(null));
    }

    @Test
    void isCurrentSchema_isFalseWithoutABoundSchema() {
        assertFalse(SchemaThreadLocal.isCurrentSchema(null));
        assertFalse(SchemaThreadLocal.isCurrentSchema("single"));

        SchemaThreadLocal.setSchema("");

        assertFalse(SchemaThreadLocal.isCurrentSchema(""));
    }
}
