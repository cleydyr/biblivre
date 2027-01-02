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

import biblivre.core.AbstractBO;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.file.BiblivreFile;
import biblivre.core.file.DiskFile;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.utils.*;
import biblivre.core.utils.PgDumpCommand.Format;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaDTO;
import jakarta.annotation.PreDestroy;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.output.FileWriterWithEncoding;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class BackupBO extends AbstractBO {
    private BackupDAO backupDAO;
    private DigitalMediaBO digitalMediaBO;
    private SchemaBO schemaBO;
    private ConfigurationBO configurationBO;

    private static final String BACKUP_EXTENSION = ".b5bz";
    private static final String BACKUP_CONTENT_TYPE = "application/zip";
    private static final String METADATA_FILE = "backup.meta";

    // Hidden, and not a .b5bz, so the restore list skips backups still being written.
    private static final String PARTIAL_BACKUP_PREFIX = ".biblivre-backup-";
    private static final String PARTIAL_BACKUP_SUFFIX = ".partial";

    private static final Object PUBLISH_LOCK = new Object();

    /** State of a backup as seen by the progress poller. */
    public enum JobState {
        RUNNING,
        COMPLETE,
        FAILED
    }

    /**
     * Backups run here, not in the HTTP request, which a proxy would cut off for large libraries.
     * One at a time per instance: pg_dump and zipping are heavy on the database and the disk.
     */
    private final ExecutorService backupExecutor =
            Executors.newSingleThreadExecutor(
                    Thread.ofPlatform().name("biblivre-backup-", 0).daemon(true).factory());

    // Keyed by "schema:id": backup ids come from a per-schema sequence and repeat across libraries.
    private final Set<String> activeBackups = ConcurrentHashMap.newKeySet();
    private final Set<String> failedBackups = ConcurrentHashMap.newKeySet();
    private final Set<String> schemasBackingUp = ConcurrentHashMap.newKeySet();

    /**
     * Starts {@link #backup} on the backup thread, bound to the caller's schema, and returns at
     * once.
     *
     * @return false if this schema already has a backup queued or running
     */
    public boolean startBackup(BackupDTO dto) {
        String schema = SchemaThreadLocal.requireSchema();
        String key = jobKey(schema, dto.getId());

        if (!schemasBackingUp.add(schema)) {
            return false;
        }

        activeBackups.add(key);

        try {
            backupExecutor.execute(() -> runBackup(schema, key, dto));
        } catch (RejectedExecutionException e) {
            activeBackups.remove(key);
            schemasBackingUp.remove(schema);
            throw e;
        }

        return true;
    }

    private void runBackup(String schema, String key, BackupDTO dto) {
        boolean succeeded = false;

        try {
            SchemaThreadLocal.withSchema(schema, () -> this.backup(dto));
            succeeded = true;
        } catch (RuntimeException e) {
            log.error(
                    "error while creating backup {} for schema {}",
                    dto.getId(),
                    schema,
                    e.getCause() != null ? e.getCause() : e);
        } finally {
            if (!succeeded) {
                // Before leaving the active set, so a poller never sees a job in neither set.
                failedBackups.add(key);
            }

            activeBackups.remove(key);
            schemasBackingUp.remove(schema);
        }
    }

    /**
     * A backup that is neither complete, failed nor running on this instance was interrupted (for
     * example the server restarted mid-backup), so it is reported as failed and the poller stops.
     */
    public JobState getJobState(BackupDTO dto) {
        String key = jobKey(SchemaThreadLocal.requireSchema(), dto.getId());

        if (failedBackups.contains(key)) {
            return JobState.FAILED;
        }

        if (Objects.equals(dto.getCurrentStep(), dto.getSteps())) {
            return JobState.COMPLETE;
        }

        return activeBackups.contains(key) ? JobState.RUNNING : JobState.FAILED;
    }

    private static String jobKey(String schema, Integer id) {
        return schema + ":" + id;
    }

    @PreDestroy
    void shutdownBackupExecutor() {
        backupExecutor.shutdownNow();
    }

    public void simpleBackup() throws BackupException {
        BackupType backupType = BackupType.FULL;
        BackupScope backupScope = this.getBackupScope(SchemaThreadLocal.get());

        ArrayList<String> list = new ArrayList<>();

        if (backupScope != BackupScope.SINGLE_SCHEMA_FROM_MULTI_SCHEMA) {
            list.add(Constants.GLOBAL_SCHEMA);
        }

        String schema = SchemaThreadLocal.get();

        if (Constants.GLOBAL_SCHEMA.equals(schema)) {
            list.addAll(schemaBO.getEnabledSchemasList());
        } else {
            list.add(schema);
        }

        Map<String, Pair<String, String>> map = new HashMap<>();

        for (String s : list) {
            if (schemaBO.isNotLoaded(s)) {
                continue;
            }

            String title = configurationBO.getString(Constants.CONFIG_TITLE);
            String subtitle = configurationBO.getString(Constants.CONFIG_SUBTITLE);
            map.put(s, Pair.of(title, subtitle));
        }

        BackupDTO dto = this.prepare(map, backupType, backupScope);
        this.backup(dto);
    }

    public BackupScope getBackupScope(String schema) {
        if (Constants.GLOBAL_SCHEMA.equals(schema)) {
            return BackupScope.MULTI_SCHEMA;
        } else if (configurationBO.isMultipleSchemasEnabled()) {
            return BackupScope.SINGLE_SCHEMA_FROM_MULTI_SCHEMA;
        } else {
            return BackupScope.SINGLE_SCHEMA;
        }
    }

    public BackupDTO prepare(
            Map<String, Pair<String, String>> schemas, BackupType type, BackupScope scope) {
        BackupDTO dto = new BackupDTO(schemas, type, scope);
        dto.setCurrentStep(0);

        int steps;
        int schemasCount = dto.getSchemas().size();
        int schemasWithMedia =
                (int)
                        dto.getSchemas().keySet().stream()
                                .filter(schema -> shouldDumpMedia(schema, type))
                                .count();

        steps =
                switch (dto.getType()) {
                    case FULL ->
                            // schema and data for each schema, media for each library + zip
                            (schemasCount * 2) + schemasWithMedia + 1;
                    case EXCLUDE_DIGITAL_MEDIA ->
                            // schema and data for each schema + zip
                            (schemasCount * 2) + 1;
                    case DIGITAL_MEDIA_ONLY ->
                            // media for each library + zip
                            schemasWithMedia + 1;
                };

        dto.setSteps(steps);

        if (this.save(dto)) {
            return dto;
        } else {
            return null;
        }
    }

    /**
     * Creates the backup file in the backup folder.
     *
     * <p>The dumps are written to a temp folder, but the zip is written straight into the backup
     * folder under a hidden {@code .partial} name that the restore list ignores, then renamed to
     * its final name. The rename stays inside one folder, so it is atomic: the backup folder never
     * holds a half-written {@code .b5bz}, and the backup only counts as complete once the file is
     * in place.
     */
    public void backup(BackupDTO dto) throws BackupException {
        if (pgDumpExecutable() == null) {
            throw new BackupException("pg_dump not found");
        }

        Path destination = this.backupDestination();
        Path tmpDir = createTempDirectory();
        Path partial = null;

        try {
            this.writeBackupContents(dto, tmpDir.toFile());

            partial =
                    Files.createTempFile(destination, PARTIAL_BACKUP_PREFIX, PARTIAL_BACKUP_SUFFIX);

            FileIOUtils.zipFolder(tmpDir.toFile(), partial.toFile());

            Path backup = publish(partial, destination, backupFileName(dto.getType(), new Date()));

            partial = null;

            dto.setBackup(backup.toFile());
            dto.increaseCurrentStep();
            this.save(dto);
        } catch (IOException e) {
            throw new BackupException("can't write backup to " + destination, e);
        } finally {
            FileUtils.deleteQuietly(tmpDir.toFile());

            if (partial != null) {
                FileUtils.deleteQuietly(partial.toFile());
            }
        }
    }

    void writeBackupContents(BackupDTO dto, File tmpDir) throws BackupException, IOException {
        BackupType type = dto.getType();

        writeBackupMetadata(dto, tmpDir);

        for (String schema : dto.getSchemas().keySet()) {
            if (type != BackupType.DIGITAL_MEDIA_ONLY) {
                dumpSchema(dto, tmpDir, schema);

                dumpData(dto, tmpDir, schema);
            }

            if (shouldDumpMedia(schema, type)) {
                dumpMedia(dto, tmpDir, schema);
            }
        }
    }

    private static Path createTempDirectory() throws BackupException {
        try {
            return Files.createTempDirectory("biblivre_backup");
        } catch (IOException e) {
            throw new BackupException("can't create temp dir", e);
        }
    }

    /**
     * The folder new backups go to: the configured backup folder, else {@code ~/Biblivre}, else the
     * temp folder, which is also where {@link RestoreBO} looks when there is no usable backup
     * folder.
     */
    Path backupDestination() {
        File destination = this.getServerBackupDestination();

        if (destination == null) {
            File tempDirectory = FileUtils.getTempDirectory();

            log.warn(
                    "no writable backup folder; saving backups to the temp folder {}, which may be"
                            + " cleaned up",
                    tempDirectory);

            return tempDirectory.toPath();
        }

        String configuredPath = configurationBO.getString(Constants.CONFIG_BACKUP_PATH);

        if (StringUtils.isNotBlank(configuredPath)
                && !destination.equals(new File(configuredPath))) {
            log.warn(
                    "configured backup folder {} doesn't exist; saving backups to {} instead",
                    configuredPath,
                    destination);
        }

        return destination.toPath();
    }

    // Format: Biblivre Backup 2012-09-08 12h01m22s Full.b5bz
    static String backupFileName(BackupType type, Date date) {
        return String.format(
                "Biblivre Backup %1$tY-%1$tm-%1$td %1$tHh%1$tMm%1$tSs %2$s%3$s",
                date, StringUtils.capitalize(type.toString()), BACKUP_EXTENSION);
    }

    /**
     * Renames the finished {@code partial} file to {@code fileName} in {@code destination}, adding
     * " (2)", " (3)"... when that name is taken, so a backup never overwrites another one.
     */
    static Path publish(Path partial, Path destination, String fileName) throws IOException {
        synchronized (PUBLISH_LOCK) {
            Path target = availableName(destination, fileName);

            try {
                return Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                // Without REPLACE_EXISTING this fails rather than overwrite an existing backup.
                return Files.move(partial, target);
            }
        }
    }

    private static Path availableName(Path destination, String fileName) {
        String baseName = StringUtils.removeEnd(fileName, BACKUP_EXTENSION);
        Path candidate = destination.resolve(fileName);

        for (int i = 2; Files.exists(candidate, LinkOption.NOFOLLOW_LINKS); i++) {
            candidate = destination.resolve(baseName + " (" + i + ")" + BACKUP_EXTENSION);
        }

        return candidate;
    }

    File pgDumpExecutable() {
        return DatabaseUtils.getPgDump();
    }

    /** Only library schemas have digital media; {@code global} never does. */
    static boolean shouldDumpMedia(String schema, BackupType type) {
        return !Constants.GLOBAL_SCHEMA.equals(schema)
                && (type == BackupType.FULL || type == BackupType.DIGITAL_MEDIA_ONLY);
    }

    private static void writeBackupMetadata(BackupDTO dto, File tmpDir) throws IOException {
        File meta = new File(tmpDir, METADATA_FILE);

        try (Writer writer =
                FileWriterWithEncoding.builder()
                        .setFile(meta)
                        .setCharset(Constants.DEFAULT_CHARSET)
                        .get()) {

            writer.write(new RestoreOperation(dto).toJSONString());
        }
    }

    /**
     * @return the backup, or null if it doesn't exist or belongs to another library
     */
    public BackupDTO get(Integer id) {
        BackupDTO dto = this.backupDAO.get(id);

        return dto != null && isAccessible(dto) ? dto : null;
    }

    /**
     * Each library has its own backups table, but restoring a backup taken under another library
     * name brings that library's rows along, and they point to its files in the shared folder.
     */
    public List<BackupDTO> list() {
        return this.backupDAO.list().stream().filter(this::isAccessible).toList();
    }

    public BackupDTO getLastBackup() {
        // Login calls this: without a restriction one row is enough, so older ones aren't read.
        List<BackupDTO> list = isRestrictedToOwnBackups() ? this.list() : this.backupDAO.list(1);

        return list.stream().findFirst().orElse(null);
    }

    private boolean isAccessible(BackupDTO dto) {
        return isAccessible(dto.getSchemas().keySet());
    }

    /**
     * Whether the library bound to this thread may use a backup of {@code schemas}. With multiple
     * libraries enabled, a library may only use backups of itself alone: one that also holds other
     * libraries belongs to the global administration. The {@code global} schema doesn't count:
     * older library backups have it too. The global administration and single-library installations
     * may use any backup.
     */
    boolean isAccessible(Set<String> schemas) {
        if (!isRestrictedToOwnBackups()) {
            return true;
        }

        Set<String> libraries = new HashSet<>(schemas);
        libraries.remove(Constants.GLOBAL_SCHEMA);

        return libraries.equals(Set.of(SchemaThreadLocal.requireSchema()));
    }

    /**
     * The file to send when the backup is downloaded. Library backups used to include the global
     * schema, so for a library that shares the server with others it is left out of those: the file
     * sent is then a temporary copy, deleted once closed.
     *
     * <p>The file's own metadata decides, not the row in the backups table: a restore replaces that
     * table, so its paths may lead anywhere. A file of another library is treated as missing.
     *
     * @throws IOException if the row points to a file that isn't a backup
     */
    public DiskFile getDownloadFile(BackupDTO dto) throws IOException {
        File backup = dto.getBackup();

        if (backup == null || !backup.exists()) {
            return new DiskFile(backup, BACKUP_CONTENT_TYPE);
        }

        // Fails for any file that isn't a backup.
        Set<String> schemas = readSchemas(backup);

        if (!isRestrictedToOwnBackups()) {
            return new DiskFile(backup, BACKUP_CONTENT_TYPE);
        }

        if (!isAccessible(schemas)) {
            log.warn("backup {} points to a file of another library: {}", dto.getId(), backup);

            return new DiskFile(null, BACKUP_CONTENT_TYPE);
        }

        if (!schemas.contains(Constants.GLOBAL_SCHEMA)) {
            return new DiskFile(backup, BACKUP_CONTENT_TYPE);
        }

        // Unlike File.createTempFile, readable by the server's own account only.
        File copy = Files.createTempFile("biblivre-download-", ".partial").toFile();

        try {
            copyWithoutGlobalSchema(backup, copy);
        } catch (IOException | RuntimeException e) {
            FileUtils.deleteQuietly(copy);

            throw e;
        }

        DiskFile file =
                new DiskFile(copy, BACKUP_CONTENT_TYPE) {
                    @Override
                    public void close() {
                        FileUtils.deleteQuietly(copy);
                    }
                };

        // Same name and date on every request, so an interrupted download can resume.
        file.setName(backup.getName());
        file.setLastModified(backup.lastModified());

        return file;
    }

    private static Set<String> readSchemas(File backup) throws IOException {
        try (ZipFile zip = ZipFile.builder().setFile(backup).get()) {
            ZipArchiveEntry entry = zip.getEntry(METADATA_FILE);

            if (entry == null) {
                throw new IOException("no " + METADATA_FILE + " in " + backup);
            }

            return Set.copyOf(readMetadata(zip, entry).getJSONObject("schemas").keySet());
        } catch (JSONException e) {
            throw new IOException("unreadable " + METADATA_FILE + " in " + backup, e);
        }
    }

    private static JSONObject readMetadata(ZipFile zip, ZipArchiveEntry entry) throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            return new JSONObject(new String(input.readAllBytes(), Constants.DEFAULT_CHARSET));
        }
    }

    private static void copyWithoutGlobalSchema(File backup, File copy) throws IOException {
        try (ZipFile source = ZipFile.builder().setFile(backup).get();
                ZipArchiveOutputStream target = new ZipArchiveOutputStream(copy.toPath())) {
            for (ZipArchiveEntry entry : Collections.list(source.getEntries())) {
                String name = entry.getName();

                if (name.startsWith(Constants.GLOBAL_SCHEMA + ".")
                        || name.startsWith(Constants.GLOBAL_SCHEMA + "/")) {
                    continue;
                }

                if (!METADATA_FILE.equals(name)) {
                    // Raw: the media in a backup can be large, so it isn't compressed again.
                    target.addRawArchiveEntry(entry, source.getRawInputStream(entry));
                    continue;
                }

                JSONObject metadata = readMetadata(source, entry);
                metadata.getJSONObject("schemas").remove(Constants.GLOBAL_SCHEMA);

                ZipArchiveEntry metadataEntry = new ZipArchiveEntry(METADATA_FILE);
                metadataEntry.setTime(entry.getTime());

                target.putArchiveEntry(metadataEntry);
                target.write(metadata.toString().getBytes(Constants.DEFAULT_CHARSET));
                target.closeArchiveEntry();
            }
        }
    }

    private boolean isRestrictedToOwnBackups() {
        return getBackupScope(SchemaThreadLocal.requireSchema())
                == BackupScope.SINGLE_SCHEMA_FROM_MULTI_SCHEMA;
    }

    public boolean save(BackupDTO dto) {
        return this.backupDAO.save(dto);
    }

    public String getBackupPath() {
        String path = configurationBO.getString(Constants.CONFIG_BACKUP_PATH);

        if (StringUtils.isBlank(path) || FileIOUtils.doesNotExists(path)) {
            File home = new File(System.getProperty("user.home"));
            File biblivre = new File(home, "Biblivre");

            if (createBiblivreDirectoryIfNeeded(biblivre, home)) {
                return null;
            }

            path = biblivre.getAbsolutePath();
        }

        return path;
    }

    public File getServerBackupDestination() {
        String path = this.getBackupPath();

        return FileIOUtils.getWritablePath(path);
    }

    /**
     * Copies the digital media of library {@code schema} into {@code path}.
     *
     * <p>The digital media DAO reads the library bound to the thread, which is the request's
     * schema: {@code global} when the backup is started from the multi-library administration. The
     * library being exported is bound for the duration of the export, then the request's schema is
     * restored.
     *
     * <p>{@link SchemaThreadLocal#withSchema} wraps every failure in a {@link RuntimeException};
     * the original is rethrown so callers still see a {@link BackupException} or the DAO's own
     * exception.
     */
    void exportDigitalMedia(String schema, File path) throws BackupException {
        try {
            SchemaThreadLocal.withSchema(schema, () -> exportBoundDigitalMedia(schema, path));
        } catch (RuntimeException wrapper) {
            switch (wrapper.getCause()) {
                case BackupException backupException -> throw backupException;
                case RuntimeException runtimeException -> throw runtimeException;
                case null, default -> throw wrapper;
            }
        }
    }

    private void exportBoundDigitalMedia(String schema, File path) throws BackupException {
        List<DigitalMediaDTO> list = digitalMediaBO.list();

        for (DigitalMediaDTO dto : list) {
            BiblivreFile file = digitalMediaBO.load(dto.getId(), dto.getName());

            if (file == null) {
                throw new BackupException(
                        "digital media "
                                + dto.getId()
                                + " ("
                                + dto.getName()
                                + ") was not found in schema "
                                + schema);
            }

            File destination =
                    new File(
                            path,
                            dto.getId()
                                    + "_"
                                    + TextUtils.removeNonLettersOrDigits(dto.getName(), "-"));

            try (file;
                    OutputStream writer = Files.newOutputStream(destination.toPath())) {
                file.copy(writer);
            } catch (IOException ioException) {
                throw new BackupException(
                        "can't export digital media " + dto.getId() + " from schema " + schema,
                        ioException);
            }
        }
    }

    void dumpDatabase(ProcessBuilder processBuilder) throws BackupException {
        processBuilder.redirectErrorStream(true);

        Process process;

        try {
            process = processBuilder.start();
        } catch (IOException ioException) {
            throw new BackupException("can't start pg_dump", ioException);
        }

        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            List<String> output = new ArrayList<>();
            String line;

            while ((line = reader.readLine()) != null) {
                output.add(line);

                if (log.isDebugEnabled()) {
                    log.debug(line);
                }
            }

            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new BackupException(pgDumpFailure(exitCode, output));
            }
        } catch (IOException ioException) {
            throw new BackupException("can't read pg_dump output", ioException);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            throw new BackupException("pg_dump was interrupted", interruptedException);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private static String pgDumpFailure(int exitCode, List<String> output) {
        String message = "pg_dump exited with status " + exitCode;

        if (output.isEmpty()) {
            return message;
        }

        return message + ": " + String.join(System.lineSeparator(), output);
    }

    private void dumpDatabase(PgDumpCommand command) throws BackupException {
        this.dumpDatabase(new ProcessBuilder(command.getCommands()));
    }

    private void dump(
            BackupDTO dto,
            String schema,
            File backupFile,
            boolean isSchemaOnly,
            boolean isDataOnly,
            String excludeTablePattern,
            String includeTablePattern)
            throws BackupException {

        File pgdump = pgDumpExecutable();

        if (pgdump == null) {
            throw new BackupException("pg_dump not found");
        }

        InetSocketAddress defaultAddress =
                new InetSocketAddress(
                        DatabaseUtils.getDatabaseHostName(),
                        Integer.parseInt(DatabaseUtils.getDatabasePort()));

        Format defaultFormat = Format.PLAIN;

        this.dumpDatabase(
                new PgDumpCommand(
                        pgdump,
                        defaultAddress,
                        Constants.DEFAULT_CHARSET,
                        defaultFormat,
                        schema,
                        backupFile,
                        isSchemaOnly,
                        isDataOnly,
                        excludeTablePattern,
                        includeTablePattern));

        dto.increaseCurrentStep();
        this.save(dto);
    }

    private void dumpData(BackupDTO dto, File tmpDir, String schema) throws BackupException {
        File dataBackup = new File(tmpDir, schema + ".data.b5b");
        boolean isSchemaOnly = false;
        boolean isDataOnly = true;
        String excludeTablePattern = schema + ".digital_media";

        dump(dto, schema, dataBackup, isSchemaOnly, isDataOnly, excludeTablePattern, null);
    }

    private void dumpSchema(BackupDTO dto, File tmpDir, String schema) throws BackupException {
        File schemaBackup = new File(tmpDir, schema + ".schema.b5b");
        boolean isSchemaOnly = true;
        boolean isDataOnly = false;

        dump(dto, schema, schemaBackup, isSchemaOnly, isDataOnly, null, null);
    }

    private void dumpMedia(BackupDTO dto, File tmpDir, String schema) throws BackupException {
        File mediaBackup = new File(tmpDir, schema + ".media.b5b");
        boolean isSchemaOnly = false;
        boolean isDataOnly = true;
        String includeTablePattern = schema + ".digital_media";

        dump(dto, schema, mediaBackup, isSchemaOnly, isDataOnly, null, includeTablePattern);

        File schemaBackup = schemaBackupDirectory(tmpDir, schema);

        if (!schemaBackup.mkdir()) {
            throw new BackupException("can't create schema backup directory " + schemaBackup);
        }

        this.exportDigitalMedia(schema, schemaBackup);
        this.save(dto);
    }

    static File schemaBackupDirectory(File tmpDir, String schema) throws BackupException {
        Path base = tmpDir.toPath().toAbsolutePath().normalize();
        Path schemaDirectory = base.resolve(schema).normalize();

        if (!schemaDirectory.startsWith(base) || schemaDirectory.equals(base)) {
            throw new BackupException("invalid schema name for backup: " + schema);
        }

        return schemaDirectory.toFile();
    }

    private static boolean createBiblivreDirectoryIfNeeded(File biblivre, File home) {
        return !biblivre.exists() && home.isDirectory() && home.canWrite() && !biblivre.mkdir();
    }

    public Set<String> listDatabaseSchemas() {
        return backupDAO.listDatabaseSchemas();
    }

    @Autowired
    public void setBackupDAO(BackupDAO backupDAO) {
        this.backupDAO = backupDAO;
    }

    @Autowired
    public void setDigitalMediaBO(DigitalMediaBO digitalMediaBO) {
        this.digitalMediaBO = digitalMediaBO;
    }

    @Autowired
    public void setSchemaBO(SchemaBO schemaBO) {
        this.schemaBO = schemaBO;
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }
}
