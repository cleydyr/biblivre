/*
 * ******************************************************************************
 *  * Este arquivo é parte do Biblivre5.
 *  *
 *  * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 *  * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 *  * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 *  * Licença, ou (caso queira) qualquer versão posterior.
 *  *
 *  * Este programa é distribuído na esperança de que possa ser  útil,
 *  * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 *  * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 *  * Licença Pública Geral GNU para maiores detalhes.
 *  *
 *  * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 *  * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *  *
 *  * @author Cleydyr de Albuquerque <cleydyr@biblivre.cloud>
 *  *****************************************************************************
 */

package biblivre.administration.backup;

import biblivre.administration.backup.BackupStatementChecker.Action;
import biblivre.administration.backup.exception.RestoreException;
import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import biblivre.administration.setup.State;
import biblivre.core.function.UnsafeRunnable;
import biblivre.core.utils.CharPool;
import biblivre.core.utils.Constants;
import biblivre.database.util.PostgreSQLStatementIterable;
import biblivre.digitalmedia.DigitalMediaDAO;
import biblivre.digitalmedia.DigitalMediaSchema;
import biblivre.digitalmedia.StorageLocation;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RestoreService {
    private DataSource datasource;

    private DigitalMediaDAO digitalMediaDAO;

    /**
     * Runs a script that ships with the application, with no limits on its content. Files from a
     * backup go through {@link #processRestore(File, String)}.
     */
    public void processTrustedScript(File script) throws RestoreException {
        runScript(
                script,
                statement -> {
                    if (isFunctionOrTriggerRelated(statement)
                            || isOwnershipOrPrivilegeRelated(statement)) {
                        return Action.SKIP;
                    }

                    return statement.startsWith("COPY ") ? Action.COPY : Action.EXECUTE;
                });
    }

    /**
     * Restores a file of a backup.
     *
     * @param schema the schema the file holds, under its name in the backup; the file can't touch
     *     any other
     * @throws RestoreStatementRefusedException if the file holds something else than a backup of
     *     that schema; the statements before it have already run
     */
    public void processRestore(File restore, String schema) throws RestoreException {
        try (BackupStatementChecker checker = new BackupStatementChecker(schema)) {
            processRestore(restore, checker);
        }
    }

    private void processRestore(File restore, BackupStatementChecker checker)
            throws RestoreException {
        runScript(
                restore,
                statement -> {
                    Action action = checker.check(statement);

                    if (action == Action.LARGE_OBJECT) {
                        throw new RestoreStatementRefusedException(
                                "Large objects are only allowed in the media file of a backup");
                    }

                    return action;
                });
    }

    @FunctionalInterface
    private interface StatementPolicy {
        Action actionFor(String statement) throws RestoreException;
    }

    private void runScript(File restore, StatementPolicy policy) throws RestoreException {

        if (restore == null) {
            log.info("===== Skipping File 'null' =====");
            return;
        }

        if (!restore.exists()) {
            log.info(
                    "===== Skipping File '{}' =====",
                    restore.getName()); // NOPMD - suppressed GuardLogStatement - TODO explain
            // reason for suppression
            return;
        }

        log.info("===== Restoring File '{}' =====", restore.getName());

        try (BufferedReader bufferedReader = Files.newBufferedReader(restore.toPath())) {
            ObservableIterator<Character> sourceIterator =
                    new ObservableIterator<>(
                            new BufferedReaderIterator(bufferedReader),
                            c -> {
                                if (c == CharPool.NEW_LINE) {
                                    State.incrementCurrentStep();
                                }
                            });

            PostgreSQLStatementIterable postgreSQLStatementIterable =
                    new PostgreSQLStatementIterable(sourceIterator);

            for (String statement : postgreSQLStatementIterable) {
                String executableStatement = stripPsqlMetaCommands(statement);

                if (executableStatement.isBlank()) {
                    continue;
                }

                switch (policy.actionFor(executableStatement)) {
                    case SKIP -> {}
                    case COPY -> executePostgresCopyCommand(executableStatement, sourceIterator);
                    default -> writeLine(executableStatement);
                }
            }
        } catch (IOException e) {
            throw new RestoreException(e);
        }
    }

    public static boolean isFunctionOrTriggerRelated(String statement) {
        return Arrays.stream(FILTERED_OUT_STATEMENT_PREFIXES).anyMatch(statement::startsWith);
    }

    /**
     * Ownership and grants name roles of the database the backup came from, which the target
     * database may not have. Skipping them leaves restored objects owned by the restoring user.
     */
    public static boolean isOwnershipOrPrivilegeRelated(String statement) {
        return OWNER_TO_PATTERN.matcher(statement).find()
                || PRIVILEGE_STATEMENT_PATTERN.matcher(statement).find();
    }

    static String stripPsqlMetaCommands(String statement) {
        String remaining = statement;

        while (remaining.startsWith("\\")) {
            String stripped = remaining.replaceFirst("^\\\\[A-Za-z.]+(?:\\s+\\S+)?\\s*", "");

            if (stripped.equals(remaining)) {
                return "";
            }

            remaining = stripped;
        }

        return remaining;
    }

    private void executePostgresCopyCommand(String copyCommand, Iterator<Character> sourceIterator)
            throws RestoreException {
        sourceIterator.next(); // Skip the first character (new line) of the COPY command

        try (Connection connection = datasource.getConnection()) {
            connection.setAutoCommit(false);

            PGConnection pgConnection = connection.unwrap(PGConnection.class);

            CopyManager copyManager = pgConnection.getCopyAPI();

            copyManager.copyIn(copyCommand, new PostgresCopyDataReader(sourceIterator));

            connection.commit();
        } catch (SQLException | IOException e) {
            throw new RestoreException(e);
        }
    }

    private void setPGSearchPath(String schema) throws RestoreException {
        writeLine(
                """
                        SET search_path = %s, pg_catalog
                        """
                        .formatted(quoteName(schema)));
    }

    /**
     * Runs the changes {@code work} makes through this service in one transaction: either all of
     * them take effect or none.
     */
    public void inTransaction(UnsafeRunnable work) throws RestoreException {
        try (Connection connection = datasource.getConnection()) {
            connection.setAutoCommit(false);

            transaction.set(connection);

            boolean completed = false;

            try {
                work.run();

                completed = true;
            } finally {
                transaction.remove();

                if (completed) {
                    connection.commit();
                } else {
                    connection.rollback();
                }
            }
        } catch (RestoreException e) {
            throw e;
        } catch (Exception e) {
            throw new RestoreException(e);
        }
    }

    private void writeLine(String newLine) throws RestoreException {
        execute(
                connection -> {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute(newLine);
                    }
                });
    }

    /** Uses the transaction of this thread, if there is one, or else commits right away. */
    private void execute(SqlWork work) throws RestoreException {
        Connection shared = transaction.get();

        try {
            if (shared != null) {
                work.run(shared);

                return;
            }

            try (Connection connection = datasource.getConnection()) {
                connection.setAutoCommit(false);

                work.run(connection);

                connection.commit();
            }
        } catch (SQLException e) {
            throw new RestoreException(e);
        }
    }

    @FunctionalInterface
    private interface SqlWork {
        void run(Connection connection) throws SQLException;
    }

    private final ThreadLocal<Connection> transaction = new ThreadLocal<>();

    private record ObservableIterator<T>(Iterator<T> iterator, Consumer<T> inspector)
            implements Iterator<T> {

        @Override
        public boolean hasNext() {
            return iterator.hasNext();
        }

        @Override
        public T next() {
            T next = iterator.next();

            inspector.accept(next);

            return next;
        }
    }

    public void removeNonExistingPGSchemaFromSchemasTable() throws RestoreException {
        writeLine(
                """
                        DELETE FROM "global".schemas
                        WHERE "schema" not in
                            (SELECT schema_name FROM information_schema.schemata)
                        """);
    }

    public static long getStepsFromMediaFolder(File tmpDir, String schema) {
        File mediaFolder = new File(tmpDir, schema);

        if (!mediaFolder.exists() || !mediaFolder.isDirectory()) {
            return 0;
        }

        return Arrays.stream(Objects.requireNonNull(mediaFolder.listFiles()))
                .filter(file -> DIGITAL_MEDIA_FILE_PATTERN.matcher(file.getName()).find())
                .count();
    }

    public void deleteSchemaFromSchemasTable(String originalSchemaName) throws RestoreException {
        executeUpdate("DELETE FROM \"global\".schemas WHERE \"schema\" = ?", originalSchemaName);
    }

    public void addSchemaToSchemaTable(String targetSchemaName, String schemaTitle)
            throws RestoreException {
        executeUpdate(
                "INSERT INTO \"global\".schemas (schema, name) VALUES (?, ?)",
                targetSchemaName,
                schemaTitle);
    }

    private void executeUpdate(String sql, String... parameters) throws RestoreException {
        execute(
                connection -> {
                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        for (int i = 0; i < parameters.length; i++) {
                            statement.setString(i + 1, parameters[i]);
                        }

                        statement.executeUpdate();
                    }
                });
    }

    private static String quoteName(String name) {
        return '"' + name.replace("\"", "\"\"") + '"';
    }

    public void dropSchema(String schemaToBeDeleted) throws RestoreException {
        writeLine(
                """
                        DROP SCHEMA %s CASCADE
                        """
                        .formatted(quoteName(schemaToBeDeleted)));
    }

    public void dropSchemaIfExists(String schemaToBeDeleted) throws RestoreException {
        writeLine(
                """
                        DROP SCHEMA IF EXISTS %s CASCADE
                        """
                        .formatted(quoteName(schemaToBeDeleted)));
    }

    public void deleteAllDigitalMedia(String schemaToBeDeleted) throws RestoreException {
        writeLine(
                """
                        DELETE FROM %s.digital_media
                        """
                        .formatted(quoteName(schemaToBeDeleted)));
    }

    private static String buildUpdateDigitalMediaQuery(String mediaId, StorageLocation location) {
        String blob = location.blob() != null ? "'%d'".formatted(location.blob()) : "NULL";
        String storageKey = location.storageKey().replace("'", "''");

        return "UPDATE digital_media SET blob = %s, storage_key = '%s' WHERE id = '%s';"
                .formatted(blob, storageKey, mediaId);
    }

    // A backup taken before storage_key existed brings a digital_media table without it.
    private void ensureStorageKeyColumn() throws RestoreException {
        for (String sql : DigitalMediaSchema.STORAGE_KEY_COLUMN) {
            writeLine(sql + ";");
        }
    }

    /**
     * Restored rows still say where the media was when the backup was taken. That place may belong
     * to another library now, or have been put there on purpose, so only the media that came in the
     * backup gets a location again.
     */
    private void forgetMediaLocations(String schema) throws RestoreException {
        setPGSearchPath(schema);

        ensureStorageKeyColumn();

        writeLine("UPDATE digital_media SET blob = NULL, storage_key = NULL;");

        writeLine(DigitalMediaSchema.PENDING_UPLOAD_TABLE);

        writeLine("DELETE FROM digital_media_pending_upload;");
    }

    private void processMediaRestoreFolder(File path, String schema, String targetSchema)
            throws RestoreException {
        if (path == null) {
            log.info("===== Skipping File 'null' =====");
            return;
        }

        if (!path.exists() || !path.isDirectory()) {
            log.info("===== Skipping File '{}' =====", path.getName());
            return;
        }

        for (File file : Objects.requireNonNull(path.listFiles())) {
            Matcher fileMatcher = DIGITAL_MEDIA_FILE_PATTERN.matcher(file.getName());

            if (!fileMatcher.find()) {
                continue;
            }

            log.info("===== Restoring File '{}' =====", file.getName());

            String mediaId = fileMatcher.group(1);

            StorageLocation location = digitalMediaDAO.importFile(file, targetSchema);

            State.incrementCurrentStep();

            String newLine = buildUpdateDigitalMediaQuery(mediaId, location);

            writeLine(newLine);
        }
    }

    /**
     * Restores one library under its name in the backup. The library is renamed to {@code
     * targetSchema} only afterwards, but media keys already carry the target name, so their prefix
     * names the library that owns them.
     */
    public void processSchemaRestores(
            File path, String extension, String schema, String targetSchema)
            throws RestoreException {

        try (BackupStatementChecker checker = new BackupStatementChecker(schema)) {
            processSchemaAndData(path, extension, schema, checker);

            State.writeLog("Processing media for '" + schema + "'");

            processMediaRestore(new File(path, schema + ".media." + extension), schema, checker);
        }

        processMediaRestoreFolder(
                new File(path, schema), schema, StringUtils.defaultIfBlank(targetSchema, schema));
    }

    /** Restores the global schema, which has no media. */
    public void processGlobalRestore(File path, String extension) throws RestoreException {
        try (BackupStatementChecker checker = new BackupStatementChecker(Constants.GLOBAL_SCHEMA)) {
            processSchemaAndData(path, extension, Constants.GLOBAL_SCHEMA, checker);
        }
    }

    private void processSchemaAndData(
            File path, String extension, String schema, BackupStatementChecker checker)
            throws RestoreException {
        State.writeLog("Processing schema for '" + schema + "'");

        processRestore(new File(path, schema + ".schema." + extension), checker);

        State.writeLog("Processing data for '" + schema + "'");

        processRestore(new File(path, schema + ".data." + extension), checker);
    }

    public void processSchemaRenames(Map<String, String> preRenameSchemas) throws RestoreException {
        for (Map.Entry<String, String> entry : preRenameSchemas.entrySet()) {
            String originalSchemaName = entry.getKey();

            String finalSchemaName = entry.getValue();

            State.writeLog(
                    "Renaming schema %s to %s".formatted(originalSchemaName, finalSchemaName));

            changePGSchemaName(originalSchemaName, finalSchemaName);
        }
    }

    private void changePGSchemaName(String originalSchemaName, String finalSchemaName)
            throws RestoreException {
        writeLine(
                """
                        ALTER SCHEMA %s RENAME TO %s
                        """
                        .formatted(quoteName(originalSchemaName), quoteName(finalSchemaName)));
    }

    private void processsOpenOid(String line, Map<Long, Long> oidMap) throws RestoreException {
        Matcher loOpenMatcher = LO_OPEN_COMMAND_PATTERN.matcher(line);

        if (!loOpenMatcher.find()) {
            return;
        }

        Long oid = Long.valueOf(loOpenMatcher.group(2));

        String newLine = loOpenMatcher.replaceFirst("$1" + oidMap.get(oid) + "$3");

        writeLine(newLine);
    }

    private void processMediaRestore(File restore, String schema, BackupStatementChecker checker)
            throws RestoreException {

        if (restore == null) {
            log.info("===== Skipping File 'null' =====");
            return;
        }

        if (!restore.exists()) {
            log.info("===== Skipping File '{}' =====", restore.getName());

            // The other files of the backup may have brought media rows too.
            forgetMediaLocations(schema);

            return;
        }

        log.info("===== Restoring File '{}' =====", restore.getName());

        try (BufferedReader bufferedReader = Files.newBufferedReader(restore.toPath())) {
            ObservableIterator<Character> sourceIterator =
                    new ObservableIterator<>(
                            new BufferedReaderIterator(bufferedReader),
                            (c) -> {
                                if (c == CharPool.NEW_LINE) {
                                    State.incrementCurrentStep();
                                }
                            });

            PostgreSQLStatementIterable postgreSQLStatementIterable =
                    new PostgreSQLStatementIterable(sourceIterator);

            Map<Long, Long> oidMap = new HashMap<>();

            for (String statement : postgreSQLStatementIterable) {
                String executableStatement = stripPsqlMetaCommands(statement);

                if (executableStatement.isBlank()) {
                    continue;
                }

                switch (checker.check(executableStatement)) {
                    case SKIP -> {}
                    case COPY -> executePostgresCopyCommand(executableStatement, sourceIterator);
                    case LARGE_OBJECT -> processLOLine(executableStatement, oidMap);
                    case EXECUTE -> writeLine(executableStatement);
                }
            }

            forgetMediaLocations(schema);

            for (Map.Entry<Long, Long> entry : oidMap.entrySet()) {
                String query =
                        buildUpdateDigitalMediaQuery(
                                String.valueOf(entry.getKey()),
                                StorageLocation.largeObject(entry.getValue()));

                writeLine(query);
            }
        } catch (IOException e) {
            throw new RestoreException(e);
        }
    }

    private void processLOLine(String line, Map<Long, Long> oidMap) throws RestoreException {

        if (line.startsWith("SELECT pg_catalog.lo_create")) {
            processNewOid(line, oidMap);
        } else if (line.startsWith("SELECT pg_catalog.lo_open")) {
            processsOpenOid(line, oidMap);
        } else {
            writeLine(line);
        }
    }

    private void processNewOid(String line, Map<Long, Long> oidMap) {
        Matcher loCreateMatcher = LO_CREATE_COMMAND_PATTERN.matcher(line);

        if (loCreateMatcher.find()) {
            Long currentOid = Long.valueOf(loCreateMatcher.group(1));

            Long newOid = digitalMediaDAO.createOID();

            log.info("Creating new OID (old: {}, new: {})", currentOid, newOid);

            oidMap.put(currentOid, newOid);
        }
    }

    private static final String[] FILTERED_OUT_STATEMENT_PREFIXES =
            new String[] {"CREATE FUNCTION", "ALTER FUNCTION", "CREATE TRIGGER"};

    private static final Pattern OWNER_TO_PATTERN =
            Pattern.compile("^ALTER\\s.*\\sOWNER\\s+TO\\s", Pattern.DOTALL);

    private static final Pattern PRIVILEGE_STATEMENT_PATTERN =
            Pattern.compile("^(GRANT|REVOKE|ALTER\\s+DEFAULT\\s+PRIVILEGES)\\s");

    private static final Pattern LO_OPEN_COMMAND_PATTERN =
            Pattern.compile("(.*lo_open\\(')(.*?)(',.*)");

    private static final Pattern DIGITAL_MEDIA_FILE_PATTERN = Pattern.compile("^(\\d+)_(.*)$");

    private static final Pattern LO_CREATE_COMMAND_PATTERN =
            Pattern.compile("lo_create\\('(.*?)'\\)");

    @Autowired
    public void setDataSource(DataSource datasource) {
        this.datasource = datasource;
    }

    @Autowired
    public void setDigitalMediaDAO(DigitalMediaDAO digitalMediaDAO) {
        this.digitalMediaDAO = digitalMediaDAO;
    }
}
