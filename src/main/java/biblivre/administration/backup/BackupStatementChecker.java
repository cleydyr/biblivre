package biblivre.administration.backup;

import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;

/**
 * Decides which statements of a backup file may run. A backup can be uploaded, so its SQL is not
 * trusted: only the statements {@code pg_dump} writes for a Biblivre schema are accepted, and only
 * on objects of the schema the backup belongs to. Anything not recognized is refused.
 *
 * <p>Use one instance for all the files of a schema, in order: it remembers what they create.
 */
final class BackupStatementChecker {
    enum Action {
        EXECUTE,
        COPY,
        LARGE_OBJECT,
        SKIP
    }

    private enum Type {
        WORD,
        QUOTED_NAME,
        STRING,
        NUMBER,
        SYMBOL,
        END
    }

    private record Token(Type type, String text) {}

    private static final int SHOWN_STATEMENT_LENGTH = 200;

    /**
     * Deliberately knows no comments, dollar quotes or prefixed strings such as {@code E''}, and no
     * backslashes other than in the hexadecimal data of large objects. PostgreSQL could split such
     * text differently than this pattern, so a statement with any of them is refused.
     */
    private static final Pattern TOKEN =
            Pattern.compile(
                    "\\s*+(?:(?<word>[A-Za-z_][A-Za-z0-9_]*+)(?!['\"$&])"
                            + "|\"(?<quoted>[^\"\\x00]++(?:\"\"[^\"\\x00]*+)*+)\""
                            + "|'(?<string>\\\\x[0-9a-fA-F]*+"
                            + "|[^'\\\\\\x00]*+(?:''[^'\\\\\\x00]*+)*+)'"
                            + "|(?<number>[0-9]++(?:\\.[0-9]++)?)(?![A-Za-z0-9_.])"
                            + "|(?<symbol>::|<=|>=|<>|!=|[(),;.=<>+\\-\\[\\]]))");

    private static final Pattern SKIPPED =
            Pattern.compile("^(?:COMMENT ON\\s|ALTER LARGE OBJECT\\s|BEGIN;|COMMIT;)");

    /** Settings a dump may change, each with the values it may take. */
    private static final Map<String, Set<String>> SETTINGS =
            Map.ofEntries(
                    Map.entry("statement_timeout", Set.of("0")),
                    Map.entry("lock_timeout", Set.of("0")),
                    Map.entry("idle_in_transaction_session_timeout", Set.of("0")),
                    Map.entry("transaction_timeout", Set.of("0")),
                    Map.entry("client_encoding", Set.of("utf8")),
                    Map.entry("standard_conforming_strings", Set.of("on")),
                    Map.entry("check_function_bodies", Set.of("false")),
                    Map.entry("xmloption", Set.of("content")),
                    Map.entry("client_min_messages", Set.of("warning")),
                    Map.entry("row_security", Set.of("off")),
                    Map.entry("escape_string_warning", Set.of("off")),
                    Map.entry("default_tablespace", Set.of("")),
                    Map.entry("default_table_access_method", Set.of("heap")),
                    Map.entry("default_with_oids", Set.of("false")));

    private static final Set<String> SIMPLE_TYPES =
            Set.of(
                    "bigint",
                    "boolean",
                    "bpchar",
                    "bytea",
                    "date",
                    "integer",
                    "json",
                    "jsonb",
                    "numeric",
                    "oid",
                    "real",
                    "smallint",
                    "text",
                    "tsvector",
                    "uuid");

    private static final Set<String> INDEX_METHODS =
            Set.of("btree", "hash", "gin", "gist", "hnsw", "ivfflat");

    /** The only functions an expression may call. */
    private static final Set<String> EXPRESSION_FUNCTIONS =
            Set.of("now", "lower", "upper", "length", "btrim", "coalesce");

    /** Words that can come before a parenthesis without being a function call. */
    private static final Set<String> EXPRESSION_KEYWORDS =
            Set.of("and", "or", "not", "is", "null", "any", "array", "in", "varying", "character");

    private static final Set<String> FORBIDDEN_IN_EXPRESSIONS =
            Set.of("select", "from", "with", "table", "values", "operator", "collate", "over");

    private final String schema;

    /** Tables and sequences the backup created, the only ones it may name without the schema. */
    private final Set<String> createdObjects = new HashSet<>();

    private boolean schemaCreated;

    /**
     * @param schema the schema the backup holds, under its name in the backup
     */
    BackupStatementChecker(String schema) {
        this.schema = schema;
    }

    /**
     * @throws RestoreStatementRefusedException if the statement is not one a backup may hold
     */
    Action check(String statement) throws RestoreStatementRefusedException {
        if (SKIPPED.matcher(statement).find()
                || RestoreService.isFunctionOrTriggerRelated(statement)
                || RestoreService.isOwnershipOrPrivilegeRelated(statement)) {
            return Action.SKIP;
        }

        try {
            Action action = new Parser(tokenize(statement)).statement();

            // The restore finds the object ids in these by their text, so it must be the usual.
            require(action != Action.LARGE_OBJECT || statement.startsWith("SELECT pg_catalog.lo"));

            return action;
        } catch (UnexpectedTokenException | StackOverflowError e) {
            // Nesting deep enough to overflow is never in a real backup.
            throw new RestoreStatementRefusedException(
                    "Statement not allowed in the backup of '%s': %s"
                            .formatted(
                                    schema,
                                    StringUtils.abbreviate(statement, SHOWN_STATEMENT_LENGTH)));
        }
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new UnexpectedTokenException();
        }
    }

    private static List<Token> tokenize(String statement) {
        List<Token> tokens = new ArrayList<>();
        String text = statement.stripTrailing();
        Matcher matcher = TOKEN.matcher(text);
        int position = 0;

        while (position < text.length()) {
            if (!matcher.region(position, text.length()).lookingAt()) {
                throw new UnexpectedTokenException();
            }

            tokens.add(token(matcher));

            position = matcher.end();
        }

        tokens.add(new Token(Type.END, ""));

        return tokens;
    }

    private static Token token(Matcher matcher) {
        if (matcher.group("word") != null) {
            // PostgreSQL folds unquoted names to lower case.
            return new Token(Type.WORD, matcher.group("word").toLowerCase(Locale.ROOT));
        }

        if (matcher.group("quoted") != null) {
            return new Token(Type.QUOTED_NAME, matcher.group("quoted").replace("\"\"", "\""));
        }

        if (matcher.group("string") != null) {
            return new Token(Type.STRING, matcher.group("string").replace("''", "'"));
        }

        if (matcher.group("number") != null) {
            return new Token(Type.NUMBER, matcher.group("number"));
        }

        return new Token(Type.SYMBOL, matcher.group("symbol"));
    }

    private static final class UnexpectedTokenException extends RuntimeException {
        UnexpectedTokenException() {
            super(null, null, false, false);
        }
    }

    private final class Parser {
        private final List<Token> tokens;
        private int position;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Action statement() {
            Action action = Action.EXECUTE;

            if (accept("set")) {
                setting();
            } else if (accept("select")) {
                action = select();
            } else if (accept("copy")) {
                copy();
                action = Action.COPY;
            } else if (accept("create")) {
                create();
            } else {
                expect("alter");
                alter();
            }

            expect(";");

            if (peek().type() != Type.END) {
                throw new UnexpectedTokenException();
            }

            return action;
        }

        private void setting() {
            String name = name();

            if (!accept("=")) {
                expect("to");
            }

            if (name.equals("search_path")) {
                ownSchema();

                if (accept(",")) {
                    expect("pg_catalog");
                }

                return;
            }

            require(
                    SETTINGS.getOrDefault(name, Set.of())
                            .contains(next().text().toLowerCase(Locale.ROOT)));
        }

        private Action select() {
            expect("pg_catalog");
            expect(".");

            String function = name();

            expect("(");

            Action action = Action.EXECUTE;

            switch (function) {
                case "set_config" -> {
                    require(string().equals("search_path"));
                    expect(",");
                    require(string().isEmpty());
                    expect(",");
                    expect("false");
                }
                case "setval" -> {
                    ownObject(string());
                    expect(",");
                    integer();
                    expect(",");
                    require(acceptBoolean());
                }
                case "lo_create", "lo_open", "lowrite", "lo_close" -> {
                    largeObject(function);
                    action = Action.LARGE_OBJECT;
                }
                default -> throw new UnexpectedTokenException();
            }

            expect(")");

            return action;
        }

        private void largeObject(String function) {
            switch (function) {
                case "lo_create" -> require(string().matches("\\d+"));
                case "lo_open" -> {
                    require(string().matches("\\d+"));
                    expect(",");
                    integer();
                }
                case "lowrite" -> {
                    integer();
                    expect(",");
                    require(string().matches("\\\\x[0-9a-fA-F]*"));
                }
                default -> integer();
            }
        }

        private void copy() {
            ownObject();

            if (peek("(")) {
                names();
            }

            expect("from");
            expect("stdin");
        }

        private void create() {
            if (accept("schema")) {
                ownSchema();
                schemaCreated = true;
            } else if (accept("table")) {
                newObject();
                table();
            } else if (accept("sequence")) {
                newObject();
                sequenceOptions();
            } else {
                accept("unique");
                expect("index");
                name();
                expect("on");
                accept("only");
                ownObject();
                index();
            }
        }

        private void table() {
            expect("(");

            if (accept(")")) {
                return;
            }

            do {
                if (accept("constraint")) {
                    name();
                    tableConstraint();
                } else {
                    name();
                    type();
                    columnOptions();
                }
            } while (accept(","));

            expect(")");
        }

        private void columnOptions() {
            while (!peek(",") && !peek(")")) {
                if (accept("default")) {
                    defaultValue();
                    continue;
                }

                if (accept("constraint")) {
                    name();
                }

                expect("not");
                expect("null");
            }
        }

        private void type() {
            String type = word();

            switch (type) {
                case "character" -> {
                    accept("varying");
                    size();
                }
                case "numeric" -> size();
                case "double" -> expect("precision");
                case "time", "timestamp" -> {
                    size();

                    if (!accept("with")) {
                        expect("without");
                    }

                    expect("time");
                    expect("zone");
                }
                case "public" -> {
                    // The pgvector extension, the only one Biblivre installs.
                    expect(".");
                    expect("vector");
                    size();
                }
                default -> require(SIMPLE_TYPES.contains(type));
            }

            while (accept("[")) {
                expect("]");
            }
        }

        private void size() {
            if (accept("(")) {
                integer();

                if (accept(",")) {
                    integer();
                }

                expect(")");
            }
        }

        /** Runs for each restored row, so it takes no function other than these. */
        private void defaultValue() {
            if (accept("nextval")) {
                expect("(");

                ownObject(string());
                expect("::");

                expect("regclass");
                expect(")");

                return;
            }

            if (accept("now")) {
                expect("(");
                expect(")");

                return;
            }

            if (accept("current_timestamp") || accept("null") || acceptBoolean()) {
                castToType();

                return;
            }

            if (accept("(")) {
                defaultValue();
                expect(")");
            } else if (peek().type() == Type.STRING) {
                string();
            } else {
                number();
            }

            castToType();
        }

        private void castToType() {
            while (accept("::")) {
                type();
            }
        }

        private void sequenceOptions() {
            while (!peek(";")) {
                if (accept("as")) {
                    type();
                } else if (accept("start")) {
                    accept("with");
                    integer();
                } else if (accept("increment")) {
                    accept("by");
                    integer();
                } else if (accept("no")) {
                    require(accept("minvalue") || accept("maxvalue") || accept("cycle"));
                } else if (accept("minvalue") || accept("maxvalue") || accept("cache")) {
                    integer();
                } else {
                    expect("cycle");
                }
            }
        }

        private void index() {
            expect("using");
            require(INDEX_METHODS.contains(word()));
            expect("(");

            do {
                indexElement();
            } while (accept(","));

            expect(")");

            if (accept("with")) {
                expect("(");

                do {
                    word();
                    expect("=");
                    require(next().text().matches("\\w+"));
                } while (accept(","));

                expect(")");
            }

            if (accept("where")) {
                expression();
            }
        }

        private void indexElement() {
            if (peek("(")) {
                expression();
            } else if (EXPRESSION_FUNCTIONS.contains(peek().text())
                    && tokens.get(position + 1).text().equals("(")) {
                word();
                expression();
            } else {
                name();
            }

            // Operator class and order.
            while (peek().type() == Type.WORD) {
                if (accept("public")) {
                    expect(".");
                    require(word().startsWith("vector_"));
                } else {
                    require(word().matches("\\w+_ops|asc|desc|nulls|first|last"));
                }
            }
        }

        /**
         * A condition or computed index value, in parentheses. It can combine columns, constants
         * and operators, but call only a few harmless functions.
         */
        private void expression() {
            expect("(");

            int depth = 1;
            Token previous = null;

            while (depth > 0) {
                Token token = next();

                if (token.type() == Type.END || is(token, ";") || is(token, ".")) {
                    throw new UnexpectedTokenException();
                }

                if (token.type() == Type.WORD) {
                    require(!FORBIDDEN_IN_EXPRESSIONS.contains(token.text()));
                }

                if (previous != null && is(previous, "::")) {
                    position--;
                    type();
                    previous = null;
                    continue;
                }

                if (is(token, "(")) {
                    require(!isFunctionCall(previous));
                    depth++;
                } else if (is(token, ")")) {
                    depth--;
                }

                previous = token;
            }
        }

        private boolean isFunctionCall(Token beforeParenthesis) {
            if (beforeParenthesis == null || beforeParenthesis.type() == Type.SYMBOL) {
                return false;
            }

            return beforeParenthesis.type() != Type.WORD
                    || !(EXPRESSION_FUNCTIONS.contains(beforeParenthesis.text())
                            || EXPRESSION_KEYWORDS.contains(beforeParenthesis.text()));
        }

        private void alter() {
            if (accept("sequence")) {
                ownObject();
                expect("owned");
                expect("by");
                ownColumn();

                return;
            }

            expect("table");
            accept("only");
            ownObject();

            if (accept("add")) {
                expect("constraint");
                name();
                tableConstraint();

                return;
            }

            if (accept("cluster")) {
                expect("on");
                name();

                return;
            }

            expect("alter");
            expect("column");
            name();
            expect("set");

            if (accept("statistics")) {
                integer();
            } else if (accept("storage")) {
                require(Set.of("plain", "external", "extended", "main").contains(word()));
            } else {
                expect("default");
                defaultValue();
            }
        }

        private void tableConstraint() {
            if (accept("check")) {
                expression();

                if (accept("not")) {
                    expect("valid");
                }

                return;
            }

            if (accept("foreign")) {
                expect("key");
                names();
                expect("references");
                ownObject();
                names();
                foreignKeyOptions();

                return;
            }

            if (accept("primary")) {
                expect("key");
            } else {
                expect("unique");
            }

            names();
            deferrable();
        }

        private void foreignKeyOptions() {
            while (accept("on")) {
                require(accept("update") || accept("delete"));

                if (accept("set")) {
                    require(accept("null") || accept("default"));
                } else if (accept("no")) {
                    expect("action");
                } else {
                    require(accept("cascade") || accept("restrict"));
                }
            }

            deferrable();

            if (accept("not")) {
                expect("valid");
            }
        }

        private void deferrable() {
            if (accept("deferrable") && accept("initially")) {
                expect("deferred");
            }
        }

        private void names() {
            expect("(");

            do {
                name();
            } while (accept(","));

            expect(")");
        }

        private void ownSchema() {
            require(name().equals(schema));
        }

        /**
         * A table or sequence of the schema. Older dumps leave the schema out. Then it must be one
         * the backup created, as any other name could be found in {@code public} or {@code
         * pg_catalog}, which are in the search path too.
         */
        private void ownObject() {
            String name = name();

            if (accept(".")) {
                require(name.equals(schema));
                name();
            } else {
                require(createdObjects.contains(name));
            }
        }

        /**
         * Without its schema created first, an unqualified object would end up in {@code public}.
         */
        private void newObject() {
            String name = name();

            if (accept(".")) {
                require(name.equals(schema));
                name = name();
            } else {
                require(schemaCreated);
            }

            createdObjects.add(name);
        }

        private void ownColumn() {
            String first = name();
            expect(".");
            name();

            if (accept(".")) {
                require(first.equals(schema));
                name();
            } else {
                require(createdObjects.contains(first));
            }
        }

        /** The same, for a name inside a string, as in {@code nextval('library.users_id_seq')}. */
        private void ownObject(String text) {
            Parser parser = new Parser(tokenize(text));

            parser.ownObject();

            require(parser.peek().type() == Type.END);
        }

        private String name() {
            Token token = next();

            require(token.type() == Type.WORD || token.type() == Type.QUOTED_NAME);

            return token.text();
        }

        private String word() {
            Token token = next();

            require(token.type() == Type.WORD);

            return token.text();
        }

        private String string() {
            Token token = next();

            require(token.type() == Type.STRING);

            return token.text();
        }

        private void number() {
            accept("-");

            require(next().type() == Type.NUMBER);
        }

        private void integer() {
            accept("-");

            Token token = next();

            require(token.type() == Type.NUMBER && StringUtils.isNumeric(token.text()));
        }

        private boolean acceptBoolean() {
            return accept("true") || accept("false");
        }

        private Token peek() {
            return tokens.get(position);
        }

        private boolean peek(String text) {
            return is(peek(), text);
        }

        private Token next() {
            Token token = peek();

            if (token.type() != Type.END) {
                position++;
            }

            return token;
        }

        private boolean accept(String text) {
            if (!peek(text)) {
                return false;
            }

            position++;

            return true;
        }

        private void expect(String text) {
            require(accept(text));
        }

        /** Whether the token is this keyword or symbol. A quoted name or string never is. */
        private static boolean is(Token token, String text) {
            return (token.type() == Type.WORD || token.type() == Type.SYMBOL)
                    && token.text().equals(text);
        }
    }
}
