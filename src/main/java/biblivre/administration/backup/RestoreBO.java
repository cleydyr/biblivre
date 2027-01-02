/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.administration.backup;

import static biblivre.core.SchemaThreadLocal.withGlobalSchema;
import static biblivre.core.SchemaThreadLocal.withSchema;

import biblivre.administration.backup.exception.RestoreException;
import biblivre.administration.backup.exception.RestoreStatementRefusedException;
import biblivre.administration.setup.State;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.Updates;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.schemas.SchemaDAO;
import biblivre.core.schemas.SchemaDTO;
import biblivre.core.utils.Constants;
import biblivre.core.utils.FileIOUtils;
import biblivre.login.InitialAdminPassword;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class RestoreBO {

    private static final String[] ALLOWED_BACKUP_EXTENSIONS = new String[] {"b4bz", "b5bz"};

    // Schema names have no hyphen, so the owner can't be confused with the rest of the name.
    private static final Pattern OWNED_UPLOAD_PATTERN =
            Pattern.compile("upload-(?<owner>[a-zA-Z0-9_]+)-[0-9a-f-]{36}\\.b[45]bz");

    private BackupBO backupBO;

    private RestoreService restoreService;

    /**
     * List the backup files in the server backup destination that the current library may restore.
     *
     * @return a list of RestoreOperation objects.
     * @throws RestoreException if the backup files' integrity is compromised.
     */
    public List<RestoreOperation> list() throws RestoreException {
        List<RestoreOperation> list = new ArrayList<>();

        for (File backupFile : listBackupFiles()) {
            if (isUploadOfAnotherLibrary(backupFile)) {
                continue;
            }

            RestoreOperation restoreOperation = RestoreBO.fromBackupMetadata(backupFile);

            if (restoreOperation.isValid() && isAccessible(restoreOperation)) {
                list.add(restoreOperation);
            }
        }

        sortRestores(list);

        return list;
    }

    /**
     * Restore a backup file.
     *
     * @param restoreOperation the backup file to be restored.
     * @param mediaRestoreOperation the media backup file to be restored.
     * @return true if the restore was successful, false otherwise.
     * @throws RestoreException if the backup file is corrupted.
     */
    public boolean restore(
            RestoreOperation restoreOperation, RestoreOperation mediaRestoreOperation)
            throws RestoreException {
        if (isInvalid(restoreOperation)) {
            throw new ValidationException(
                    "administration.maintenance.backup.error." + "corrupted_backup_file");
        }

        validateSchemaNames(restoreOperation);

        File tempExplodedBackup = null;

        try {
            tempExplodedBackup = FileIOUtils.unzip(restoreOperation.getBackup());

            String extension = getExtension(restoreOperation);

            if (mediaRestoreOperation != null) {
                movePartialFiles(mediaRestoreOperation, tempExplodedBackup);
            }

            countRestoreSteps(restoreOperation, tempExplodedBackup, extension);

            boolean restoreBackup;

            try {
                restoreBackup = restoreBackup(restoreOperation, tempExplodedBackup);
            } finally {
                // The restore rewrites global.schemas with plain SQL, bypassing SchemaDAO, so its
                // cached library list is stale either way.
                schemaDAO.invalidateCache();
            }

            tryUpdates();

            return restoreBackup;
        } catch (RestoreStatementRefusedException e) {
            log.warn("Refused to restore {}", restoreOperation.getBackup(), e);
            State.writeLog(e.getMessage());

            throw new ValidationException(
                    "administration.maintenance.backup.error.corrupted_backup_file", e);
        } catch (IOException e) {
            throw new RestoreException(e);
        } finally {
            // Also after a failure: it holds the library's data, logins included.
            FileUtils.deleteQuietly(tempExplodedBackup);
        }
    }

    /**
     * Get a restore operation from a backup file.
     *
     * <p>Only the files {@link #list} looks at are accepted, so {@code filename} can't point
     * outside the backup folder. A backup of another library is reported as not found, so the
     * answer doesn't reveal that it exists.
     *
     * @param filename the backup file name.
     * @return a RestoreOperation object from the backup file.
     * @throws RestoreException if the backup file is not found or the current library may not
     *     restore it.
     * @throws ValidationException if a library uploaded a backup of several libraries.
     */
    public RestoreOperation getRestoreOperation(String filename) throws RestoreException {
        File backup =
                listBackupFiles().stream()
                        .filter(file -> file.getName().equals(filename))
                        .findFirst()
                        .orElseThrow(RestoreBO::backupFileNotFound);

        if (isUploadOfAnotherLibrary(backup)) {
            throw backupFileNotFound();
        }

        RestoreOperation restoreOperation = fromBackupMetadata(backup);

        if (!isAccessible(restoreOperation)) {
            throw backupFileNotFound();
        }

        if (isAmbiguousForCurrentLibrary(restoreOperation)) {
            throw new ValidationException(
                    "administration.maintenance.backup.error.multiple_libraries_in_upload");
        }

        return restoreOperation;
    }

    /**
     * The file to store an uploaded backup in, always directly inside the backup folder.
     *
     * @param extension {@code b4bz} or {@code b5bz}
     */
    public File newUploadFile(String extension) {
        Path folder = getActualServerBackupDestionation().toPath().toAbsolutePath().normalize();
        Path file = folder.resolve(newUploadFileName(extension)).normalize();

        if (!file.startsWith(folder) || !folder.equals(file.getParent())) {
            throw new ValidationException("administration.maintenance.backup.error.invalid_schema");
        }

        return file.toFile();
    }

    /**
     * The name to store an uploaded backup under. With multiple libraries enabled it carries the
     * uploading library, which then owns the file whatever library name the backup was taken under.
     * That is how a library restores its backup from another installation.
     *
     * @param extension {@code b4bz} or {@code b5bz}
     */
    String newUploadFileName(String extension) {
        String schema = SchemaThreadLocal.requireSchema();
        String uniqueName = UUID.randomUUID() + "." + extension;

        if (backupBO.getBackupScope(schema) == BackupScope.SINGLE_SCHEMA) {
            return uniqueName;
        }

        return "upload-" + schema + "-" + uniqueName;
    }

    private boolean isAccessible(RestoreOperation restoreOperation) {
        // Files of other owners were already refused, so an owner here is the current library.
        return uploadOwner(restoreOperation.getBackup()) != null
                || backupBO.isAccessible(restoreOperation.getSchemas().keySet());
    }

    /**
     * A library restores into itself, so it can't take a backup of several libraries: nothing says
     * which one should replace its data. The global administration chooses them one by one.
     */
    private boolean isAmbiguousForCurrentLibrary(RestoreOperation restoreOperation) {
        long libraries =
                restoreOperation.getSchemas().keySet().stream()
                        .filter(schema -> !Constants.GLOBAL_SCHEMA.equals(schema))
                        .count();

        return libraries > 1
                && backupBO.getBackupScope(SchemaThreadLocal.requireSchema())
                        == BackupScope.SINGLE_SCHEMA_FROM_MULTI_SCHEMA;
    }

    private boolean isUploadOfAnotherLibrary(File backup) {
        String owner = uploadOwner(backup);

        return owner != null && !backupBO.isAccessible(Set.of(owner));
    }

    private static String uploadOwner(File backup) {
        Matcher matcher = OWNED_UPLOAD_PATTERN.matcher(backup.getName());

        return matcher.matches() ? matcher.group("owner") : null;
    }

    private static RestoreException backupFileNotFound() {
        return new RestoreException(
                "administration.maintenance.backup.error.backup_file_not_found");
    }

    private Collection<File> listBackupFiles() {
        return FileUtils.listFiles(
                getActualServerBackupDestionation(), ALLOWED_BACKUP_EXTENSIONS, false);
    }

    private File getActualServerBackupDestionation() {
        File path = backupBO.getServerBackupDestination();

        if (path == null) {
            path = FileUtils.getTempDirectory();
        }
        return path;
    }

    @Autowired
    public void setBackupBO(BackupBO backupBO) {
        this.backupBO = backupBO;
    }

    private synchronized boolean restoreBackup(RestoreOperation dto, File explodedBackupDirectory)
            throws RestoreException {
        Map<String, String> restoreSchemas = dto.getRestoreSchemas();

        validateRestoreSchemas(restoreSchemas);

        RestoreContextHelper context =
                new RestoreContextHelper(dto, backupBO.listDatabaseSchemas());

        String globalSchema = Constants.GLOBAL_SCHEMA;

        State.writeLog("Starting psql");

        AtomicBoolean committing = new AtomicBoolean();

        boolean replaced = false;

        Map<String, String> completedPreRenames = new LinkedHashMap<>();

        try {
            for (Map.Entry<String, String> rename : context.getPreRenameSchemas().entrySet()) {
                restoreService.processSchemaRenames(Map.of(rename.getKey(), rename.getValue()));

                completedPreRenames.put(rename.getKey(), rename.getValue());
            }

            String extension = getExtension(dto);

            if (restoreSchemas.containsKey(globalSchema)) {
                processGlobalSchema(explodedBackupDirectory, extension);
            }

            for (String schema : restoreSchemas.keySet()) {
                if (globalSchema.equals(schema)) {
                    continue;
                }

                withSchema(
                        schema,
                        () ->
                                restoreService.processSchemaRestores(
                                        explodedBackupDirectory,
                                        extension,
                                        schema,
                                        restoreSchemas.get(schema)));
            }

            restoreService.inTransaction(
                    () -> {
                        restoreService.processSchemaRenames(context.getPostRenameSchemas());

                        restoreService.processSchemaRenames(context.getRestoreRenamedSchemas());

                        unregister(context.getDeleteSchemas().keySet());

                        postProcessRenames(dto, restoreSchemas, context);

                        restoreService.removeNonExistingPGSchemaFromSchemasTable();

                        committing.set(true);
                    });

            replaced = true;

            // Only now, as the previous data is what a failure goes back to. Not in the
            // transaction: dropping many libraries at once can exceed the locks it may hold.
            postProcessDeletes(context.getDeleteSchemas());
        } catch (Throwable exception) { // NOPMD - also after an Error the libraries must go back
            if (!replaced && !(committing.get() && mayHaveBeenReplaced(context))) {
                revertTemporarySchemaNames(context, completedPreRenames, restoreSchemas, exception);
            }

            throw toRestoreException(exception);
        }

        log.info("===== Restoring backup finished =====");

        return true;
    }

    /**
     * The transaction can take effect and still fail, when the connection drops while the commit is
     * being confirmed. Going back would then drop the restored libraries.
     */
    private boolean mayHaveBeenReplaced(RestoreContextHelper context) {
        try {
            Map<String, String> finalNames = context.getPostRenameSchemas();

            // Without renames the previous libraries are still there either way.
            return !finalNames.isEmpty()
                    && backupBO.listDatabaseSchemas().containsAll(finalNames.values());
        } catch (RuntimeException e) {
            log.error("Failed to check whether the restored libraries are in use", e);

            return true;
        }
    }

    private void revertTemporarySchemaNames(
            RestoreContextHelper context,
            Map<String, String> completedPreRenames,
            Map<String, String> restoreSchemas,
            Throwable restoreFailure) {
        try {
            State.writeLog("Restore failed; reverting temporary schema names");

            addUnconfirmedRenames(context, completedPreRenames, restoreFailure);

            for (String sourceSchemaName : restoreSchemas.keySet()) {
                // Still the original library, not a partial restore: it was never moved aside.
                if (context.getPreRenameSchemas().containsKey(sourceSchemaName)
                        && !completedPreRenames.containsKey(sourceSchemaName)) {
                    continue;
                }

                try {
                    restoreService.dropSchemaIfExists(sourceSchemaName);
                } catch (Exception dropException) {
                    log.error(
                            "Failed to drop partial schema {} after restore failure",
                            sourceSchemaName,
                            dropException);
                    restoreFailure.addSuppressed(dropException);
                }
            }

            Map<String, String> reverseRenames = new LinkedHashMap<>();

            completedPreRenames.forEach(
                    (originalSchemaName, temporarySchemaName) ->
                            reverseRenames.put(temporarySchemaName, originalSchemaName));

            restoreService.processSchemaRenames(reverseRenames);
        } catch (Exception rollbackException) {
            log.error(
                    "Failed to revert temporary schema names after restore failure",
                    rollbackException);
            restoreFailure.addSuppressed(rollbackException);
        }
    }

    /**
     * A rename can take effect and still fail, when the connection drops while the commit is being
     * confirmed. Temporary names are unique to this restore, so finding one in the database proves
     * the library was moved aside.
     */
    private void addUnconfirmedRenames(
            RestoreContextHelper context,
            Map<String, String> completedPreRenames,
            Throwable restoreFailure) {
        if (completedPreRenames.size() == context.getPreRenameSchemas().size()) {
            return;
        }

        try {
            Set<String> databaseSchemas = backupBO.listDatabaseSchemas();

            context.getPreRenameSchemas()
                    .forEach(
                            (originalSchemaName, temporarySchemaName) -> {
                                if (databaseSchemas.contains(temporarySchemaName)) {
                                    completedPreRenames.put(
                                            originalSchemaName, temporarySchemaName);
                                }
                            });
        } catch (RuntimeException e) {
            log.error("Failed to check which schemas were renamed before the failure", e);
            restoreFailure.addSuppressed(e);
        }
    }

    private static RestoreException toRestoreException(Throwable exception) {
        if (exception instanceof RestoreException restoreException) {
            return restoreException;
        }

        if (exception.getCause() instanceof RestoreException restoreException) {
            return restoreException;
        }

        return new RestoreException(exception);
    }

    private void processGlobalSchema(File directory, String extension) throws RestoreException {
        withGlobalSchema(() -> restoreService.processGlobalRestore(directory, extension));
    }

    private void postProcessRenames(
            RestoreOperation restoreOperation,
            Map<String, String> restoreSchemas,
            RestoreContextHelper context)
            throws RestoreException {

        for (Map.Entry<String, String> entry : restoreSchemas.entrySet()) {
            String targetSchemaName = entry.getValue();

            if (Constants.GLOBAL_SCHEMA.equals(targetSchemaName)) {
                continue;
            }

            String sourceSchemaName = entry.getKey();

            String schemaTitle = restoreOperation.getSchemas().get(sourceSchemaName).getLeft();

            // A library of this server may have the name the backup was taken under. It was only
            // moved aside during the restore, so it stays registered.
            boolean belongsToExistingLibrary =
                    !restoreSchemas.containsKey(Constants.GLOBAL_SCHEMA)
                            && context.getRestoreRenamedSchemas().containsValue(sourceSchemaName);

            if (!belongsToExistingLibrary) {
                restoreService.deleteSchemaFromSchemasTable(sourceSchemaName);
            }

            restoreService.addSchemaToSchemaTable(targetSchemaName, schemaTitle);
        }
    }

    private void postProcessDeletes(Map<String, String> deleteSchemas) throws RestoreException {
        for (Map.Entry<String, String> entry : deleteSchemas.entrySet()) {
            String originalSchemaName = entry.getKey();

            String schemaToBeDeleted = entry.getValue();

            State.writeLog("Droping schema " + schemaToBeDeleted);

            String globalSchema = Constants.GLOBAL_SCHEMA;

            if (!globalSchema.equals(originalSchemaName)) {
                restoreService.deleteAllDigitalMedia(schemaToBeDeleted);
            }

            restoreService.dropSchema(schemaToBeDeleted);
        }
    }

    private void unregister(Set<String> schemas) throws RestoreException {
        for (String schema : schemas) {
            if (!Constants.GLOBAL_SCHEMA.equals(schema)) {
                restoreService.deleteSchemaFromSchemasTable(schema);
            }
        }
    }

    /**
     * These names come from the backup's metadata and from the request, and end up in file paths
     * and SQL. The global schema is only ever restored as itself: a library must not become the
     * global administration, nor the other way round.
     */
    private static void validateSchemaNames(RestoreOperation restoreOperation) {
        Map<String, String> restoreSchemas = restoreOperation.getRestoreSchemas();

        if (restoreSchemas == null) {
            return;
        }

        restoreSchemas.forEach(
                (source, target) -> {
                    boolean isGlobal = Constants.GLOBAL_SCHEMA.equals(source);

                    if (!restoreOperation.getSchemas().containsKey(source)
                            || isGlobal != Constants.GLOBAL_SCHEMA.equals(target)
                            || isInvalidSchemaName(source)
                            || isInvalidSchemaName(target)) {
                        throw new ValidationException(
                                "administration.maintenance.backup.error.invalid_schema");
                    }
                });
    }

    private static boolean isInvalidSchemaName(String schema) {
        return SchemaBO.isInvalidName(schema) || "information_schema".equals(schema);
    }

    private static void validateRestoreSchemas(Map<String, String> restoreSchemas) {
        if (restoreSchemas != null && !restoreSchemas.isEmpty()) {
            return;
        }

        throw new ValidationException("administration.maintenance.backup.error.no_schema_selected");
    }

    /**
     * Get a restore operation from a backup file.
     *
     * @param backup the backup file.
     * @return a RestoreOperation object from the backup file based on the contents of the
     *     backup.meta file inside the backup.
     * @throws RestoreException if the backup file can't be read.
     */
    private static RestoreOperation fromBackupMetadata(File backup) throws RestoreException {
        try (ZipFile zipFile = new ZipFile(backup)) {
            ZipEntry metadata = zipFile.getEntry("backup.meta");

            if (metadata == null) {
                throw new RestoreException("Can't read metadata from zip file");
            }

            try (InputStream content = zipFile.getInputStream(metadata)) {
                JSONObject json = getJsonObject(content);

                RestoreOperation dto = new RestoreOperation(json);

                dto.setBackup(backup);

                if (dto.getSchemas().keySet().stream().anyMatch(RestoreBO::isInvalidSchemaName)) {
                    dto.setValid(false);
                }

                return dto;
            }
        } catch (IOException ioException) {
            log.error("Can't read zip file", ioException);

            throw new RestoreException(ioException);
        }
    }

    private static JSONObject getJsonObject(InputStream content) throws IOException {
        StringWriter writer = new StringWriter();

        IOUtils.copy(content, writer, StandardCharsets.UTF_8);

        return new JSONObject(writer.toString());
    }

    private static void countRestoreSteps(RestoreOperation dto, File tmpDir, String extension)
            throws RestoreException {
        long steps = 0;

        for (String schema : dto.getRestoreSchemas().keySet()) {
            steps += getSteps(tmpDir, schema + ".schema." + extension);

            steps += getSteps(tmpDir, schema + ".data." + extension);

            if (!Constants.GLOBAL_SCHEMA.equals(schema)) {
                steps += getSteps(tmpDir, schema + ".media." + extension);

                steps += RestoreService.getStepsFromMediaFolder(tmpDir, schema);
            }
        }

        State.setSteps(steps);
        State.writeLog(
                "Restoring "
                        + dto.getRestoreSchemas().size()
                        + " schemas for a total of "
                        + steps
                        + " SQL lines");
    }

    private static long getSteps(File tmpDir, String fileName) throws RestoreException {
        try (Stream<String> lines = Files.lines(new File(tmpDir, fileName).toPath())) {
            return lines.count();
        } catch (IOException e) {
            throw new RestoreException(e);
        }
    }

    private static void movePartialFiles(RestoreOperation partial, File tmpDir) {
        File explodedBackupDir = null;

        try {
            explodedBackupDir = FileIOUtils.unzip(partial.getBackup());

            for (File partialFile : Objects.requireNonNull(explodedBackupDir.listFiles())) {
                if ("backup.meta".equals(partialFile.getName())) {
                    FileUtils.deleteQuietly(partialFile);
                } else if (partialFile.isDirectory()) {
                    FileUtils.moveDirectoryToDirectory(partialFile, tmpDir, true);
                } else {
                    FileUtils.moveFileToDirectory(partialFile, tmpDir, true);
                }
            }

        } catch (IOException ioException) {
            throw new ValidationException(
                    "administration.maintenance.backup.error.couldnt_unzip_backup", ioException);
        } finally {
            FileUtils.deleteQuietly(explodedBackupDir);
        }
    }

    private static void sortRestores(List<RestoreOperation> list) {
        list.sort(
                Comparator.comparing(
                                RestoreOperation::getCreated,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(operation -> operation.getBackup().getName()));
    }

    private static boolean isInvalid(RestoreOperation dto) {
        return !dto.isValid() || dto.getBackup() == null || !dto.getBackup().exists();
    }

    private static String getExtension(RestoreOperation dto) {
        return dto.getBackup().getPath().endsWith("b5bz") ? "b5b" : "b4b";
    }

    private Updates updatesSuite;

    private SchemaDAO schemaDAO;

    private InitialAdminPassword initialAdminPassword;

    public void tryUpdates() {
        updatesSuite.globalUpdate();
        initialAdminPassword.tryReplaceShippedPasswords(Constants.GLOBAL_SCHEMA);

        for (SchemaDTO schema : schemaDAO.list()) {
            updatesSuite.schemaUpdate(schema.getSchema());
            initialAdminPassword.tryReplaceShippedPasswords(schema.getSchema());
        }
    }

    @Autowired
    public void setUpdates(Updates updateSuite) {
        this.updatesSuite = updateSuite;
    }

    @Autowired
    public void setInitialAdminPassword(InitialAdminPassword initialAdminPassword) {
        this.initialAdminPassword = initialAdminPassword;
    }

    @Autowired
    public void setSchemaDAO(SchemaDAO schemaDAO) {
        this.schemaDAO = schemaDAO;
    }

    @Autowired
    public void setRestoreService(RestoreService restoreService) {
        this.restoreService = restoreService;
    }
}
