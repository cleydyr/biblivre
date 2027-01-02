package biblivre.administration.backup;

import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.sqlcj.pgparser.PgParser;
import org.sqlcj.pgparser.nodes.A_ArrayExpr;
import org.sqlcj.pgparser.nodes.A_Const;
import org.sqlcj.pgparser.nodes.A_Expr;
import org.sqlcj.pgparser.nodes.AlterSeqStmt;
import org.sqlcj.pgparser.nodes.AlterTableCmd;
import org.sqlcj.pgparser.nodes.AlterTableStmt;
import org.sqlcj.pgparser.nodes.BoolExpr;
import org.sqlcj.pgparser.nodes.BooleanValue;
import org.sqlcj.pgparser.nodes.CoalesceExpr;
import org.sqlcj.pgparser.nodes.ColumnDef;
import org.sqlcj.pgparser.nodes.ColumnRef;
import org.sqlcj.pgparser.nodes.Constraint;
import org.sqlcj.pgparser.nodes.CopyStmt;
import org.sqlcj.pgparser.nodes.CreateSchemaStmt;
import org.sqlcj.pgparser.nodes.CreateSeqStmt;
import org.sqlcj.pgparser.nodes.CreateStmt;
import org.sqlcj.pgparser.nodes.DefElem;
import org.sqlcj.pgparser.nodes.FloatValue;
import org.sqlcj.pgparser.nodes.FuncCall;
import org.sqlcj.pgparser.nodes.IndexElem;
import org.sqlcj.pgparser.nodes.IndexStmt;
import org.sqlcj.pgparser.nodes.IntegerValue;
import org.sqlcj.pgparser.nodes.Node;
import org.sqlcj.pgparser.nodes.NodeList;
import org.sqlcj.pgparser.nodes.NullTest;
import org.sqlcj.pgparser.nodes.RangeVar;
import org.sqlcj.pgparser.nodes.RawStmt;
import org.sqlcj.pgparser.nodes.ResTarget;
import org.sqlcj.pgparser.nodes.SQLValueFunction;
import org.sqlcj.pgparser.nodes.ScanToken;
import org.sqlcj.pgparser.nodes.SelectStmt;
import org.sqlcj.pgparser.nodes.StringValue;
import org.sqlcj.pgparser.nodes.TypeCast;
import org.sqlcj.pgparser.nodes.TypeName;
import org.sqlcj.pgparser.nodes.VariableSetStmt;

/**
 * Decides which statements of a backup file may run. A backup can be uploaded, so its SQL is not
 * trusted: only the statements {@code pg_dump} writes for a Biblivre schema are accepted, and only
 * on objects of the schema the backup belongs to. Anything not recognized is refused.
 *
 * <p>PostgreSQL's own parser reads the statements, so this class only holds the rules. They name
 * every field of the parse tree that may be set. Any other field that is set refuses the statement,
 * including fields a later version of PostgreSQL adds.
 *
 * <p>Use one instance for all the files of a schema, in order: it remembers what they create.
 */
final class BackupStatementChecker implements AutoCloseable {
    enum Action {
        EXECUTE,
        COPY,
        LARGE_OBJECT,
        SKIP
    }

    private static final int SHOWN_STATEMENT_LENGTH = 200;

    private static final Pattern SKIPPED =
            Pattern.compile("^(?:COMMENT ON\\s|ALTER LARGE OBJECT\\s|BEGIN;|COMMIT;)");

    /** Not parsed, as it can hold a whole file: it is enough that it has only hexadecimal data. */
    private static final Pattern LARGE_OBJECT_DATA =
            Pattern.compile("SELECT pg_catalog\\.lowrite\\([0-9]++, '\\\\x[0-9a-fA-F]*+'\\);\\s*+");

    /**
     * The fields that may be set in each type of node, as {@code field} or, to limit its values,
     * {@code field=VALUE|VALUE}.
     */
    private static final Map<Class<?>, Map<String, Set<String>>> RULES =
            Map.ofEntries(
                    allow(CreateSchemaStmt.class, "schemaname"),
                    allow(CreateStmt.class, "relation", "tableElts", "oncommit=ONCOMMIT_NOOP"),
                    allow(ColumnDef.class, "colname", "typeName", "isLocal", "constraints"),
                    allow(
                            Constraint.class,
                            "contype=CONSTR_NOTNULL|CONSTR_DEFAULT|CONSTR_CHECK|CONSTR_PRIMARY"
                                    + "|CONSTR_UNIQUE|CONSTR_FOREIGN",
                            "conname",
                            "deferrable",
                            "initdeferred",
                            "isEnforced",
                            "skipValidation",
                            "initiallyValid",
                            "rawExpr",
                            "keys",
                            "pktable",
                            "fkAttrs",
                            "pkAttrs",
                            "fkMatchtype=s",
                            "fkUpdAction=a|r|c|n|d",
                            "fkDelAction=a|r|c|n|d"),
                    allow(TypeName.class, "names", "typmods", "typemod=-1", "arrayBounds"),
                    allow(RangeVar.class, "schemaname", "relname", "inh", "relpersistence=p"),
                    allow(CreateSeqStmt.class, "sequence", "options"),
                    allow(AlterSeqStmt.class, "sequence", "options"),
                    allow(DefElem.class, "defname", "arg", "defaction=DEFELEM_UNSPEC"),
                    allow(CopyStmt.class, "relation", "attlist", "isFrom"),
                    allow(AlterTableStmt.class, "relation", "cmds", "objtype=OBJECT_TABLE"),
                    allow(
                            AlterTableCmd.class,
                            "subtype=AT_ColumnDefault|AT_AddConstraint|AT_ClusterOn"
                                    + "|AT_SetStatistics|AT_SetStorage",
                            "name",
                            "def",
                            "behavior=DROP_RESTRICT"),
                    allow(
                            IndexStmt.class,
                            "idxname",
                            "relation",
                            "accessMethod=btree|hash|gin|gist|hnsw|ivfflat",
                            "indexParams",
                            "options",
                            "whereClause",
                            "unique"),
                    allow(
                            IndexElem.class,
                            "name",
                            "expr",
                            "opclass",
                            "ordering=SORTBY_DEFAULT|SORTBY_ASC|SORTBY_DESC",
                            "nullsOrdering=SORTBY_NULLS_DEFAULT|SORTBY_NULLS_FIRST"
                                    + "|SORTBY_NULLS_LAST"),
                    allow(VariableSetStmt.class, "kind=VAR_SET_VALUE", "name", "args"),
                    allow(
                            SelectStmt.class,
                            "targetList",
                            "limitOption=LIMIT_OPTION_DEFAULT",
                            "op=SETOP_NONE"),
                    allow(ResTarget.class, "val"),
                    allow(FuncCall.class, "funcname", "args", "funcformat=COERCE_EXPLICIT_CALL"),
                    allow(SQLValueFunction.class, "op=SVFOP_CURRENT_TIMESTAMP", "typmod=-1"),
                    allow(
                            A_Expr.class,
                            "kind=AEXPR_OP|AEXPR_OP_ANY|AEXPR_IN",
                            "name",
                            "lexpr",
                            "rexpr"),
                    allow(BoolExpr.class, "boolop=AND_EXPR|OR_EXPR|NOT_EXPR", "args"),
                    allow(NullTest.class, "arg", "nulltesttype=IS_NULL|IS_NOT_NULL"),
                    allow(CoalesceExpr.class, "args"),
                    allow(A_ArrayExpr.class, "elements"),
                    allow(ColumnRef.class, "fields"),
                    allow(TypeCast.class, "arg", "typeName"),
                    allow(NodeList.class, "items"),
                    allow(A_Const.class, "val", "isnull"),
                    allow(StringValue.class, "sval"),
                    allow(IntegerValue.class, "ival"),
                    allow(FloatValue.class, "fval"),
                    allow(BooleanValue.class, "boolval"));

    /** Where a node is in the text, which says nothing about what it does. */
    private static final Set<String> POSITIONS =
            Set.of(
                    "location",
                    "argLocation",
                    "listStart",
                    "listEnd",
                    "rexprListStart",
                    "rexprListEnd");

    /** Settings a dump may change, each with the value it may take. */
    private static final Map<String, String> SETTINGS =
            Map.ofEntries(
                    Map.entry("statement_timeout", "0"),
                    Map.entry("lock_timeout", "0"),
                    Map.entry("idle_in_transaction_session_timeout", "0"),
                    Map.entry("transaction_timeout", "0"),
                    Map.entry("client_encoding", "utf8"),
                    Map.entry("standard_conforming_strings", "on"),
                    Map.entry("check_function_bodies", "false"),
                    Map.entry("xmloption", "content"),
                    Map.entry("client_min_messages", "warning"),
                    Map.entry("row_security", "off"),
                    Map.entry("escape_string_warning", "off"),
                    Map.entry("default_tablespace", ""),
                    Map.entry("default_table_access_method", "heap"),
                    Map.entry("default_with_oids", "false"));

    private static final Set<String> TYPES =
            Set.of(
                    "bool",
                    "bpchar",
                    "bytea",
                    "date",
                    "float4",
                    "float8",
                    "int2",
                    "int4",
                    "int8",
                    "json",
                    "jsonb",
                    "numeric",
                    "oid",
                    "text",
                    "time",
                    "timestamp",
                    "timestamptz",
                    "timetz",
                    "tsvector",
                    "uuid",
                    "varchar");

    /** The only functions a default, index or constraint may call, besides {@code nextval}. */
    private static final Set<String> FUNCTIONS = Set.of("now", "lower", "upper", "length", "btrim");

    private static final Set<String> OPERATORS = Set.of("=", "<>", "<", ">", "<=", ">=", "+", "-");

    /** Options of sequences and of indexes. */
    private static final Set<String> OPTIONS =
            Set.of(
                    "as",
                    "start",
                    "increment",
                    "minvalue",
                    "maxvalue",
                    "cache",
                    "cycle",
                    "fillfactor",
                    "deduplicate_items",
                    "fastupdate",
                    "buffering",
                    "m",
                    "ef_construction",
                    "lists");

    private final PgParser parser = new PgParser();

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

    @Override
    public void close() {
        parser.close();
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

        if (LARGE_OBJECT_DATA.matcher(statement).matches()) {
            return Action.LARGE_OBJECT;
        }

        try {
            return checkParsed(statement);
        } catch (RuntimeException | StackOverflowError e) {
            // Whatever the parser fails with, a statement it can't read is not run.
            throw new RestoreStatementRefusedException(
                    "Statement not allowed in the backup of '%s': %s"
                            .formatted(
                                    schema,
                                    StringUtils.abbreviate(statement, SHOWN_STATEMENT_LENGTH)));
        }
    }

    private Action checkParsed(String statement) {
        require(statement.stripTrailing().endsWith(";"));
        requirePlainText(statement);

        List<RawStmt> statements = parser.parse(statement).stmts();

        require(statements.size() == 1);

        Node node = statements.getFirst().stmt();

        return switch (node) {
            case VariableSetStmt setting -> {
                checkSetting(setting);
                yield Action.EXECUTE;
            }
            case SelectStmt select -> checkSelect(select, statement);
            case CreateSchemaStmt create -> {
                checkTree(create);
                require(create.schemaname().equals(schema));
                schemaCreated = true;
                yield Action.EXECUTE;
            }
            case CreateStmt create -> checkCreation(create, create.relation());
            case CreateSeqStmt create -> checkCreation(create, create.sequence());
            case AlterTableStmt alter -> checkTree(alter);
            case AlterSeqStmt alter -> checkTree(alter);
            case IndexStmt index -> checkTree(index);
            case CopyStmt copy -> {
                // Without a file or program, which the rules refuse, the rows come from the backup.
                require(copy.isFrom());
                checkTree(copy);
                yield Action.COPY;
            }
            default -> throw new RefusedException();
        };
    }

    /**
     * The JDBC driver also reads the statement, to find where it ends. So that both always agree, a
     * statement with comments, backslashes, dollar quotes or prefixed strings such as {@code E''}
     * is refused.
     */
    private void requirePlainText(String statement) {
        require(statement.indexOf('\\') < 0);

        // The positions of tokens are in bytes.
        byte[] text = statement.getBytes(StandardCharsets.UTF_8);

        for (ScanToken token : parser.scan(statement).tokens()) {
            switch (token.token()) {
                case SQL_COMMENT, C_COMMENT, USCONST, UIDENT, BCONST, XCONST, PARAM ->
                        throw new RefusedException();
                case SCONST -> require(text[token.start()] == '\'');
                default -> {}
            }
        }
    }

    /** Without its schema created first, an unqualified object would end up in {@code public}. */
    private Action checkCreation(Record statement, RangeVar created) {
        require(schemaCreated || !created.schemaname().isEmpty());

        createdObjects.add(created.relname());

        return checkTree(statement);
    }

    private Action checkTree(Record node) {
        checkNode(node);

        return Action.EXECUTE;
    }

    private void checkNode(Object value) {
        if (value instanceof List<?> list) {
            list.forEach(this::checkNode);

            return;
        }

        if (!(value instanceof Record node)) {
            return;
        }

        checkFields(node);

        switch (node) {
            case RangeVar object -> checkOwnObject(object);
            case TypeName type -> checkType(type);
            case FuncCall call -> {
                if (!isOwnNextval(call)) {
                    require(FUNCTIONS.contains(singleName(call.funcname())));
                }
            }
            case A_Expr expression -> require(OPERATORS.contains(singleName(expression.name())));
            case ColumnRef column -> singleName(column.fields());
            case IndexElem element -> checkOperatorClass(names(element.opclass()));
            case DefElem option -> checkOption(option);
            default -> {}
        }

        // The argument of nextval was checked above, and its type is allowed nowhere else.
        if (node instanceof FuncCall call && isOwnNextval(call)) {
            return;
        }

        for (RecordComponent field : node.getClass().getRecordComponents()) {
            checkNode(valueOf(field, node));
        }
    }

    private static void checkFields(Record node) {
        Map<String, Set<String>> allowedFields = RULES.get(node.getClass());

        require(allowedFields != null);

        for (RecordComponent field : node.getClass().getRecordComponents()) {
            Object value = valueOf(field, node);

            if (POSITIONS.contains(field.getName()) || isUnset(value)) {
                continue;
            }

            Set<String> allowedValues = allowedFields.get(field.getName());

            require(
                    allowedValues != null
                            && (allowedValues.isEmpty()
                                    || allowedValues.contains(String.valueOf(value))));
        }
    }

    /** An enum always has a meaning, so it is never unset. */
    private static boolean isUnset(Object value) {
        return switch (value) {
            case null -> true;
            case String text -> text.isEmpty();
            case Boolean flag -> !flag;
            case Number number -> number.longValue() == 0;
            case List<?> list -> list.isEmpty();
            default -> false;
        };
    }

    /**
     * A table or sequence of the schema. Older dumps leave the schema out. Then it must be one the
     * backup created, as any other name could be found in {@code public} or {@code pg_catalog},
     * which are in the search path too.
     */
    private void checkOwnObject(RangeVar object) {
        require(
                object.schemaname().isEmpty()
                        ? createdObjects.contains(object.relname())
                        : object.schemaname().equals(schema));
    }

    /** The same, for a name inside a string, as in {@code nextval('library.users_id_seq')}. */
    private void checkOwnObject(String name) {
        requirePlainText(name);
        require(StringUtils.containsNone(name, "(;"));

        // The parser reads only whole statements.
        List<RawStmt> statements = parser.parse("COPY " + name + " FROM stdin").stmts();

        require(statements.size() == 1 && statements.getFirst().stmt() instanceof CopyStmt);

        checkTree((CopyStmt) statements.getFirst().stmt());
    }

    private static void checkType(TypeName type) {
        List<String> names = names(type.names());

        // The parser gives types with a standard name, such as integer, as pg_catalog.int4.
        // public.vector is from pgvector, the only extension Biblivre installs.
        require(
                names.equals(List.of("public", "vector"))
                        || TYPES.contains(names.getLast())
                                && (names.size() == 1
                                        || names.size() == 2
                                                && names.getFirst().equals("pg_catalog")));
    }

    private boolean isOwnNextval(FuncCall call) {
        if (!names(call.funcname()).equals(List.of("nextval"))) {
            return false;
        }

        require(call.args().size() == 1 && call.args().getFirst() instanceof TypeCast);

        TypeCast cast = (TypeCast) call.args().getFirst();

        checkFields(cast);
        checkFields(cast.typeName());
        require(singleName(cast.typeName().names()).equals("regclass"));
        checkOwnObject(constant(cast.arg()));

        return true;
    }

    private static void checkOperatorClass(List<String> names) {
        require(
                names.isEmpty()
                        || names.size() == 1 && names.getFirst().endsWith("_ops")
                        || names.size() == 2
                                && names.getFirst().equals("public")
                                && names.getLast().startsWith("vector_"));
    }

    private void checkOption(DefElem option) {
        if (!option.defname().equals("owned_by")) {
            require(OPTIONS.contains(option.defname()));

            return;
        }

        require(option.arg() instanceof NodeList);

        List<String> column = names(((NodeList) option.arg()).items());

        require(
                column.size() == 2 && createdObjects.contains(column.getFirst())
                        || column.size() == 3 && column.getFirst().equals(schema));
    }

    private void checkSetting(VariableSetStmt setting) {
        checkFields(setting);

        List<String> values =
                setting.args().stream().map(BackupStatementChecker::constant).toList();

        if (setting.name().equals("search_path")) {
            require(values.equals(List.of(schema)) || values.equals(List.of(schema, "pg_catalog")));

            return;
        }

        require(
                values.size() == 1
                        && values.getFirst()
                                .toLowerCase(Locale.ROOT)
                                .equals(SETTINGS.get(setting.name())));
    }

    private Action checkSelect(SelectStmt select, String statement) {
        checkFields(select);
        require(
                select.targetList().size() == 1
                        && select.targetList().getFirst() instanceof ResTarget);

        ResTarget target = (ResTarget) select.targetList().getFirst();

        checkFields(target);
        require(target.val() instanceof FuncCall);

        FuncCall call = (FuncCall) target.val();

        checkFields(call);

        List<String> function = names(call.funcname());

        require(function.size() == 2 && function.getFirst().equals("pg_catalog"));

        List<String> arguments =
                call.args().stream().map(BackupStatementChecker::constant).toList();

        switch (function.getLast()) {
            case "set_config" -> require(arguments.equals(List.of("search_path", "", "false")));
            case "setval" -> {
                require(arguments.size() == 3);
                checkOwnObject(arguments.getFirst());
            }
            case "lo_create", "lo_open", "lo_close" -> {
                require(arguments.stream().allMatch(StringUtils::isNumeric));

                // The restore finds the object ids in these by their text, so it must be the usual.
                require(statement.startsWith("SELECT pg_catalog.lo_"));

                return Action.LARGE_OBJECT;
            }
            default -> throw new RefusedException();
        }

        return Action.EXECUTE;
    }

    private static String constant(Node node) {
        require(node instanceof A_Const);

        return switch (((A_Const) node).val()) {
            case StringValue value -> value.sval();
            case IntegerValue value -> String.valueOf(value.ival());
            case FloatValue value -> value.fval();
            case BooleanValue value -> String.valueOf(value.boolval());
            case null, default -> throw new RefusedException();
        };
    }

    /** A name with no schema or table before it. */
    private static String singleName(List<Node> nodes) {
        List<String> names = names(nodes);

        require(names.size() == 1);

        return names.getFirst();
    }

    private static List<String> names(List<Node> nodes) {
        return nodes.stream()
                .map(
                        node -> {
                            require(node instanceof StringValue);

                            return ((StringValue) node).sval();
                        })
                .toList();
    }

    private static Object valueOf(RecordComponent field, Record node) {
        try {
            return field.getAccessor().invoke(node);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map.Entry<Class<?>, Map<String, Set<String>>> allow(
            Class<? extends Record> node, String... fields) {
        Set<String> existing = new HashSet<>();

        for (RecordComponent field : node.getRecordComponents()) {
            existing.add(field.getName());
        }

        Map<String, Set<String>> allowed = new HashMap<>();

        Arrays.stream(fields)
                .map(field -> field.split("=", 2))
                .forEach(
                        field -> {
                            if (!existing.contains(field[0])) {
                                throw new IllegalArgumentException(
                                        node.getSimpleName() + " has no " + field[0]);
                            }

                            allowed.put(
                                    field[0],
                                    field.length == 1 ? Set.of() : Set.of(field[1].split("\\|")));
                        });

        return Map.entry(node, allowed);
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new RefusedException();
        }
    }

    private static final class RefusedException extends RuntimeException {
        RefusedException() {
            super(null, null, false, false);
        }
    }
}
