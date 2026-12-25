package biblivre.administration.reports.v2.security;

import biblivre.administration.reports.v2.exception.ReportException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;

/**
 * Checks which tables and functions the SQL query of a report template uses.
 *
 * <p>The fill runs on the application's connection, whose database role can read every schema. Its
 * search path is the current library, then {@code public} and {@code pg_catalog}, so a query
 * reaches another library, the global schema or the system catalogs only by qualifying a name or by
 * calling a function that runs SQL of its own ({@code query_to_xml}, {@code set_config}...). Hence:
 *
 * <ul>
 *   <li>tables may not name a schema, and may not be system catalogs ({@code pg_*}) or the
 *       library's login table, which holds password hashes;
 *   <li>functions must be on a short list of aggregate, window, text, number and date functions;
 *   <li>the statement must be a plain {@code SELECT}: no data-modifying {@code WITH}, {@code SELECT
 *       INTO} or {@code FOR UPDATE}.
 * </ul>
 *
 * <p>Two checks enforce this, and a query must pass both. A scan of the text that follows
 * PostgreSQL's own rules for strings, quoted names and comments finds every function call and every
 * forbidden name, whatever the parser makes of the query. Then JSqlParser parses the query and a
 * walk over every object of the parse tree checks each table and function it holds; the walk reads
 * fields instead of using JSqlParser's visitors, which skip parts of a query (an {@code ORDER BY}
 * subquery, for instance). The scan refuses the syntax on which JSqlParser and PostgreSQL could
 * disagree about where a string or comment ends (backslashes, escape and Unicode strings, dollar
 * quoting, nested comments), so the tree the walk checks is the query PostgreSQL runs.
 */
final class ReportSqlChecker {

    /** Functions a query may call. None of them runs SQL, reads files or changes settings. */
    static final Set<String> ALLOWED_FUNCTIONS =
            Set.of(
                    // aggregates
                    "count",
                    "sum",
                    "avg",
                    "min",
                    "max",
                    "string_agg",
                    "array_agg",
                    "bool_and",
                    "bool_or",
                    "every",
                    "stddev",
                    "variance",
                    "grouping",
                    // window functions
                    "row_number",
                    "rank",
                    "dense_rank",
                    "percent_rank",
                    "cume_dist",
                    "ntile",
                    "lag",
                    "lead",
                    "first_value",
                    "last_value",
                    "nth_value",
                    // conditionals
                    "coalesce",
                    "nullif",
                    "greatest",
                    "least",
                    // text
                    "lower",
                    "upper",
                    "initcap",
                    "length",
                    "char_length",
                    "character_length",
                    "octet_length",
                    "trim",
                    "btrim",
                    "ltrim",
                    "rtrim",
                    "substring",
                    "substr",
                    "left",
                    "right",
                    "lpad",
                    "rpad",
                    "replace",
                    "translate",
                    "concat",
                    "concat_ws",
                    "position",
                    "strpos",
                    "split_part",
                    "repeat",
                    "reverse",
                    "starts_with",
                    "unaccent",
                    "to_char",
                    "to_date",
                    "to_number",
                    "to_timestamp",
                    // numbers
                    "abs",
                    "round",
                    "ceil",
                    "ceiling",
                    "floor",
                    "trunc",
                    "mod",
                    "div",
                    "power",
                    "sqrt",
                    "sign",
                    // dates
                    "now",
                    "date_trunc",
                    "date_part",
                    "extract",
                    "age",
                    "make_date",
                    "make_time",
                    "make_timestamp",
                    "make_interval",
                    "justify_days",
                    "justify_hours",
                    "justify_interval",
                    // arrays and rows
                    "array",
                    "row",
                    "unnest",
                    "array_length",
                    "array_to_string",
                    "string_to_array",
                    "cardinality",
                    "generate_series",
                    // casts
                    "cast");

    /** Type names that take a modifier in parentheses, such as {@code varchar(10)}. */
    private static final Set<String> TYPE_NAMES =
            Set.of(
                    "varchar",
                    "char",
                    "character",
                    "varying",
                    "numeric",
                    "decimal",
                    "float",
                    "timestamp",
                    "timestamptz",
                    "time",
                    "timetz",
                    "interval",
                    "bit",
                    "varbit");

    /** Keywords a parenthesis may follow without a function being called. */
    private static final Set<String> KEYWORDS_BEFORE_PARENTHESIS =
            Set.of(
                    "select",
                    "from",
                    "join",
                    "lateral",
                    "on",
                    "using",
                    "where",
                    "and",
                    "or",
                    "not",
                    "in",
                    "exists",
                    "any",
                    "some",
                    "all",
                    "values",
                    "as",
                    "case",
                    "when",
                    "then",
                    "else",
                    "over",
                    "filter",
                    "within",
                    "group",
                    "order",
                    "by",
                    "partition",
                    "having",
                    "distinct",
                    "union",
                    "intersect",
                    "except",
                    "is",
                    "like",
                    "ilike",
                    "similar",
                    "escape",
                    "between",
                    "limit",
                    "offset",
                    "rollup",
                    "cube",
                    "sets",
                    "with",
                    "recursive",
                    "materialized");

    /**
     * Deepest nesting of parentheses a query may have. JSqlParser backtracks on deep or unbalanced
     * nesting, taking seconds to answer, so the scan refuses it before parsing.
     */
    static final int MAX_PARENTHESIS_DEPTH = 12;

    /** Longest JSqlParser may take to parse a query, in milliseconds. */
    private static final long PARSE_TIMEOUT_MILLIS = 2000;

    /** Tables a query may not read even in its own library. */
    private static final Set<String> FORBIDDEN_TABLES = Set.of("logins");

    private ReportSqlChecker() {}

    static void check(String sql) throws ReportException {
        List<Token> tokens = tokenize(sql);

        checkTokens(tokens);

        Statement statement;

        try {
            statement =
                    CCJSqlParserUtil.parse(sql, parser -> parser.withTimeOut(PARSE_TIMEOUT_MILLIS));
        } catch (Exception | StackOverflowError e) {
            throw invalid(
                    "não foi possível interpretar a consulta. Use um único SELECT com tabelas da"
                            + " biblioteca e funções comuns.");
        }

        if (!(statement instanceof Select)) {
            throw invalid("a consulta deve ser um único SELECT.");
        }

        Set<String> relationNames = new HashSet<>();

        try {
            for (Object node : walk(statement)) {
                checkNode(node, relationNames);
            }
        } catch (RuntimeException e) {
            // A parse tree the checks do not understand is refused, never let through.
            throw invalid("não foi possível verificar a consulta.");
        }

        checkParenthesesFollowKnownNames(tokens, relationNames);
    }

    private static void checkNode(Object node, Set<String> relationNames) throws ReportException {
        switch (node) {
            case Table table -> checkTable(table);
            case Function function -> checkFunction(function.getMultipartName());
            case AnalyticExpression analytic -> checkFunction(List.of(analytic.getName()));
            case Select select -> {
                if (select instanceof PlainSelect plain
                        && plain.getIntoTables() != null
                        && !plain.getIntoTables().isEmpty()) {
                    throw invalid("SELECT INTO não é permitido.");
                }

                if (select.getForMode() != null || select.getForClause() != null) {
                    throw invalid("SELECT ... FOR não é permitido.");
                }
            }
            case WithItem<?> withItem -> {
                if (!(withItem.getParenthesedStatement() instanceof ParenthesedSelect)) {
                    throw invalid("blocos WITH devem conter apenas SELECT.");
                }

                if (withItem.getWithItemList() != null && withItem.getAliasName() != null) {
                    relationNames.add(normalize(withItem.getAliasName()));
                }
            }
            case Alias alias -> {
                // Only a relation alias has a column list: FROM (VALUES ...) AS v(a, b).
                if (alias.getAliasColumns() != null && !alias.getAliasColumns().isEmpty()) {
                    relationNames.add(normalize(alias.getName()));
                }
            }
            default -> {}
        }
    }

    private static void checkTable(Table table) throws ReportException {
        if (table.getSchemaName() != null || table.getDatabaseName() != null) {
            throw invalid(
                    "a consulta não pode indicar o esquema de uma tabela (\""
                            + table.getFullyQualifiedName()
                            + "\"). Use apenas as tabelas da biblioteca, sem prefixo.");
        }

        if (table.getName() != null) {
            checkName(normalize(table.getName()));
        }
    }

    private static void checkFunction(List<String> nameParts) throws ReportException {
        if (nameParts == null || nameParts.isEmpty()) {
            return;
        }

        if (nameParts.size() > 1) {
            throw invalid(
                    "a consulta não pode indicar o esquema de uma função (\""
                            + String.join(".", nameParts)
                            + "\").");
        }

        String name = normalize(nameParts.getFirst());

        if (!ALLOWED_FUNCTIONS.contains(name)) {
            throw forbiddenFunction(name);
        }
    }

    private static void checkName(String name) throws ReportException {
        if (name.startsWith("pg_")
                || name.equals("information_schema")
                || FORBIDDEN_TABLES.contains(name)) {
            throw invalid("a consulta não pode usar \"" + name + "\".");
        }
    }

    /** Checks every name of the text, and that parentheses are balanced and not too deep. */
    private static void checkTokens(List<Token> tokens) throws ReportException {
        int depth = 0;

        for (Token token : tokens) {
            if (token.kind() == Kind.NAME) {
                checkName(token.text());
            } else if (token.isPunctuation('(')) {
                depth++;

                if (depth > MAX_PARENTHESIS_DEPTH) {
                    throw invalid(
                            "a consulta tem mais de "
                                    + MAX_PARENTHESIS_DEPTH
                                    + " níveis de parênteses.");
                }
            } else if (token.isPunctuation(')')) {
                depth--;

                if (depth < 0) {
                    throw invalid("a consulta tem parênteses sem par.");
                }
            }
        }

        if (depth != 0) {
            throw invalid("a consulta tem parênteses sem par.");
        }
    }

    /**
     * A name followed by an opening parenthesis calls a function unless it is a keyword, a type
     * with a modifier, or a relation given a column list ({@code AS v(a, b)}, {@code WITH c(a)}).
     */
    private static void checkParenthesesFollowKnownNames(
            List<Token> tokens, Set<String> relationNames) throws ReportException {
        for (int i = 0; i + 1 < tokens.size(); i++) {
            Token token = tokens.get(i);

            if (token.kind() != Kind.NAME || !tokens.get(i + 1).isPunctuation('(')) {
                continue;
            }

            String name = token.text();

            boolean qualified = i > 0 && tokens.get(i - 1).isPunctuation('.');

            if (qualified) {
                throw invalid(
                        "a consulta não pode indicar o esquema de uma função (\"" + name + "\").");
            }

            if (!token.quoted()
                    && (KEYWORDS_BEFORE_PARENTHESIS.contains(name) || TYPE_NAMES.contains(name))) {
                continue;
            }

            if (ALLOWED_FUNCTIONS.contains(name) || relationNames.contains(name)) {
                continue;
            }

            throw forbiddenFunction(name);
        }
    }

    // Scanning

    enum Kind {
        NAME,
        STRING,
        NUMBER,
        PUNCTUATION,
    }

    /** A token of the query. Names are lower-cased unless quoted, as PostgreSQL folds them. */
    record Token(Kind kind, String text, boolean quoted) {
        boolean isPunctuation(char c) {
            return kind == Kind.PUNCTUATION && text.length() == 1 && text.charAt(0) == c;
        }
    }

    /**
     * Splits a query into tokens the way PostgreSQL does (with {@code standard_conforming_strings}
     * on), refusing syntax on which another parser could disagree with it.
     */
    static List<Token> tokenize(String sql) throws ReportException {
        List<Token> tokens = new ArrayList<>();

        int i = 0;
        int length = sql.length();

        while (i < length) {
            char c = sql.charAt(i);

            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '-' && i + 1 < length && sql.charAt(i + 1) == '-') {
                while (i < length && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
                    i++;
                }
            } else if (c == '/' && i + 1 < length && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);

                if (end < 0) {
                    throw invalid("a consulta tem um comentário /* sem fim.");
                }

                if (sql.substring(i + 2, end).contains("/*")) {
                    throw invalid("a consulta não pode ter comentários /* */ aninhados.");
                }

                i = end + 2;
            } else if (c == '\\') {
                throw invalid("a consulta não pode conter barras invertidas (\\).");
            } else if (c == '$') {
                throw invalid(
                        "a consulta não pode conter \"$\" (use $P{} para passar parâmetros).");
            } else if (c == '\'') {
                int end = endOfQuoted(sql, i, '\'');
                tokens.add(new Token(Kind.STRING, sql.substring(i + 1, end), false));
                i = end + 1;
            } else if (c == '"') {
                int end = endOfQuoted(sql, i, '"');
                String name = sql.substring(i + 1, end).replace("\"\"", "\"");
                tokens.add(new Token(Kind.NAME, name, true));
                i = end + 1;
            } else if (isNameStart(c)) {
                int end = i;

                while (end < length && isNamePart(sql.charAt(end))) {
                    end++;
                }

                String word = sql.substring(i, end);

                if (end < length && (sql.charAt(end) == '\'' || sql.charAt(end) == '&')) {
                    // E'...', U&'...', U&"...", B'...', X'...', N'...': prefixed literals.
                    throw invalid(
                            "a consulta não pode usar literais com prefixo (\""
                                    + word
                                    + sql.charAt(end)
                                    + "\"). Use textos simples entre aspas.");
                }

                tokens.add(new Token(Kind.NAME, word.toLowerCase(Locale.ROOT), false));
                i = end;
            } else if (Character.isDigit(c)) {
                int end = i;

                while (end < length
                        && (Character.isLetterOrDigit(sql.charAt(end))
                                || sql.charAt(end) == '.'
                                || sql.charAt(end) == '_')) {
                    end++;
                }

                tokens.add(new Token(Kind.NUMBER, sql.substring(i, end), false));
                i = end;
            } else {
                tokens.add(new Token(Kind.PUNCTUATION, String.valueOf(c), false));
                i++;
            }
        }

        return tokens;
    }

    /** Index of the quote that closes the literal or name opened at {@code start}. */
    private static int endOfQuoted(String sql, int start, char quote) throws ReportException {
        int i = start + 1;

        while (i < sql.length()) {
            if (sql.charAt(i) == quote) {
                if (i + 1 < sql.length() && sql.charAt(i + 1) == quote) {
                    i += 2;
                    continue;
                }

                return i;
            }

            i++;
        }

        throw invalid("a consulta tem um texto ou nome entre aspas sem fim.");
    }

    private static boolean isNameStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isNamePart(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    // Walking the parse tree

    /**
     * Every object reachable from {@code root} through the fields of JSqlParser's parse tree
     * classes, collections and arrays. Reading fields instead of using JSqlParser's visitors means
     * no part of the query can be skipped.
     */
    static List<Object> walk(Object root) {
        List<Object> found = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> pending = new ArrayDeque<>();

        push(pending, root);

        while (!pending.isEmpty()) {
            Object node = pending.pop();

            if (!seen.add(node)) {
                continue;
            }

            if (node instanceof Collection<?> collection) {
                collection.forEach(item -> push(pending, item));
                continue;
            }

            if (node instanceof Map<?, ?> map) {
                map.keySet().forEach(key -> push(pending, key));
                map.values().forEach(value -> push(pending, value));
                continue;
            }

            if (node.getClass().isArray()) {
                if (!node.getClass().getComponentType().isPrimitive()) {
                    for (int i = 0; i < Array.getLength(node); i++) {
                        push(pending, Array.get(node, i));
                    }
                }

                continue;
            }

            if (!isTreeClass(node.getClass())) {
                continue;
            }

            found.add(node);

            for (Class<?> type = node.getClass();
                    type != null && isTreeClass(type);
                    type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                        continue;
                    }

                    try {
                        field.setAccessible(true);
                        push(pending, field.get(node));
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        throw new IllegalStateException(
                                "Cannot read " + type.getName() + "." + field.getName(), e);
                    }
                }
            }
        }

        return found;
    }

    private static void push(Deque<Object> pending, Object node) {
        if (node != null) {
            pending.push(node);
        }
    }

    /**
     * Classes of the parse tree. The parser's own node and token classes, which only point back at
     * the source text, are left out.
     */
    private static boolean isTreeClass(Class<?> type) {
        String name = type.getName();

        return name.startsWith("net.sf.jsqlparser.")
                && !name.startsWith("net.sf.jsqlparser.parser.");
    }

    private static String normalize(String name) {
        if (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            return name.substring(1, name.length() - 1).replace("\"\"", "\"");
        }

        return name.toLowerCase(Locale.ROOT);
    }

    private static ReportException forbiddenFunction(String name) {
        return invalid(
                "a função \""
                        + name
                        + "\" não é permitida. Use funções de agregação, texto, números e datas,"
                        + " como count, sum, lower, to_char e date_trunc.");
    }

    private static ReportException invalid(String reason) {
        return new ReportException("Modelo de relatório recusado: " + reason);
    }
}
