package biblivre.core.utils;

import java.util.regex.Pattern;

/**
 * Validates and quotes PostgreSQL identifiers used in statements that cannot take bind parameters,
 * such as {@code SET search_path}.
 */
public final class PostgresIdentifiers {
    // Same character set SchemaBO accepts for library schema names, including mixed-case names
    // that PostgreSQL would otherwise fold to lowercase.
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("[A-Za-z0-9_]+");

    private PostgresIdentifiers() {}

    public static boolean isSafeIdentifier(String identifier) {
        return identifier != null && SAFE_IDENTIFIER.matcher(identifier).matches();
    }

    /**
     * Returns a double-quoted PostgreSQL identifier.
     *
     * @throws IllegalArgumentException if {@code identifier} is not a safe unquoted name
     */
    public static String quote(String identifier) {
        if (!isSafeIdentifier(identifier)) {
            throw new IllegalArgumentException("Invalid PostgreSQL identifier");
        }

        return '"' + identifier.replace("\"", "\"\"") + '"';
    }
}
