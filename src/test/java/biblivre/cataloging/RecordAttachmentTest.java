package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.exceptions.AuthorizationException;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.file.MemoryFile;
import biblivre.core.translations.TranslationBO;
import biblivre.core.utils.Constants;
import biblivre.digitalmedia.DigitalMediaDAO;
import biblivre.digitalmedia.DigitalMediaEncodingUtil;
import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.marc4j.marc.DataField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;
import utils.MarcUtils;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class RecordAttachmentTest extends AbstractContainerDatabaseTest {
    private static final int READER_ID = 2_000_000_024;
    private static final String NAME = "Capa";

    private static final AuthorizationPoints CATALOGER =
            new AuthorizationPoints("single", true, true, List.of("CATALOGING_BIBLIOGRAPHIC_SAVE"));

    @Autowired private BiblioRecordBO biblioRecordBO;
    @Autowired private DigitalMediaDAO digitalMediaDAO;
    @Autowired private DataSource dataSource;
    @Autowired private TranslationBO translationBO;

    private final List<RecordDTO> records = new ArrayList<>();
    private final List<Integer> media = new ArrayList<>();

    @BeforeEach
    void setSchema() {
        SchemaThreadLocal.setSchema("single");
    }

    @AfterEach
    void cleanUp() throws SQLException {
        records.forEach(biblioRecordBO::delete);
        media.forEach(digitalMediaDAO::delete);
        execute("DELETE FROM users WHERE id = ?", READER_ID);
    }

    @Test
    void removingAnAttachmentDeletesItsFile() {
        int file = saveMedia("capa.jpg");
        int record = saveRecord(RecordDatabase.MAIN);
        add(record, uri(file, "capa.jpg"));

        remove(record, uri(file, "capa.jpg"));

        assertTrue(attachments(record).isEmpty());
        assertFalse(exists(file, "capa.jpg"));
    }

    @Test
    void removingAnAttachmentKeepsTheOthers() {
        int file = saveMedia("capa.jpg");
        int other = saveMedia("verso.jpg");
        int record = saveRecord(RecordDatabase.MAIN);
        add(record, uri(file, "capa.jpg"));
        add(record, uri(other, "verso.jpg"));

        remove(record, uri(file, "capa.jpg"));

        assertEquals(
                List.of(uri(other, "verso.jpg")),
                attachments(record).stream().map(RecordAttachmentDTO::getUri).toList());
        assertTrue(exists(other, "verso.jpg"));
    }

    /** Such an attachment is listed under its file name. */
    @Test
    void removesAnAttachmentWithoutALinkText() {
        int file = saveMedia("capa.jpg");
        int record = saveRecord(RecordDatabase.MAIN);
        add(record, uri(file, "capa.jpg"));
        RecordDTO dto = biblioRecordBO.get(record);
        DataField field = (DataField) dto.getRecord().getVariableField("856");
        field.removeSubfield(field.getSubfield('y'));
        biblioRecordBO.update(dto);
        String listedName = attachments(record).getFirst().getName();

        biblioRecordBO.removeAttachment(record, uri(file, "capa.jpg"), listedName, 1, CATALOGER);

        assertTrue(attachments(record).isEmpty());
        assertFalse(exists(file, "capa.jpg"));
    }

    @Test
    void refusesAnAttachmentTheRecordDoesNotHave() {
        int file = saveMedia("Maria.jpeg");
        int record = saveRecord(RecordDatabase.MAIN);

        assertThrows(ValidationException.class, () -> remove(record, uri(file, "Maria.jpeg")));

        assertTrue(exists(file, "Maria.jpeg"));
    }

    @Test
    void refusesARecordThatDoesNotExist() {
        assertThrows(ValidationException.class, () -> remove(-5, "x"));
        assertThrows(ValidationException.class, () -> add(-5, "x"));
    }

    @Test
    void keepsAFileWhoseNameTheAttachmentGetsWrong() {
        int file = saveMedia("Maria.jpeg");

        addAndRemove(uri(file, "guess"));

        assertTrue(exists(file, "Maria.jpeg"));
    }

    @Test
    void keepsAReadersPhoto() throws SQLException {
        int photo = saveMedia("Maria.jpeg");
        execute(
                "INSERT INTO users (id, name, status, name_ascii, photo_id)"
                        + " VALUES (?, 'Maria', 'active', 'Maria', ?)",
                READER_ID,
                DigitalMediaEncodingUtil.getEncodedId(photo, "Maria.jpeg"));

        addAndRemove(uri(photo, "Maria.jpeg"));

        assertTrue(exists(photo, "Maria.jpeg"));
    }

    @Test
    void keepsAReportFile() {
        int report = saveMedia(ReportMediaRegistry.FILL_FILE_NAME);

        addAndRemove(uri(report, ReportMediaRegistry.FILL_FILE_NAME));

        assertTrue(exists(report, ReportMediaRegistry.FILL_FILE_NAME));
    }

    /** The other record writes the same link in another way. */
    @Test
    void keepsAFileAttachedToAnotherRecordUntilThatOneIsRemovedToo() {
        String name = "manhã.jpg";
        int file = saveMedia(name);
        String windowsUri =
                "/biblivre3/DigitalMediaController/?id="
                        + Base64.getEncoder()
                                .encodeToString(
                                        (file + ":" + name).getBytes(Constants.WINDOWS_CHARSET))
                                .replace("=", "%3D");
        int first = saveRecord(RecordDatabase.MAIN);
        int second = saveRecord(RecordDatabase.TRASH);
        add(first, uri(file, name));
        add(second, windowsUri);

        remove(first, uri(file, name));

        assertTrue(attachments(first).isEmpty());
        assertTrue(exists(file, name));

        remove(second, windowsUri);

        assertFalse(exists(file, name));
    }

    /** Other addresses the same file is served under. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "/single/media/?id=%s",
                "single/?controller=media&id=%s",
                "DigitalMediaController/?id=%s&id=other",
                "DigitalMediaController/?id=\n%s"
            })
    void keepsAFileAnotherRecordLinksInAnotherWay(String link) {
        int file = saveMedia("capa.jpg");
        add(
                saveRecord(RecordDatabase.MAIN),
                link.formatted(DigitalMediaEncodingUtil.getEncodedId(file, "capa.jpg")));

        addAndRemove(uri(file, "capa.jpg"));

        assertTrue(exists(file, "capa.jpg"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pt-BR", "en-US", "es"})
    void theRefusalHasATextInEveryLanguage(String language) {
        String key = "cataloging.error.attachment_not_found";

        assertFalse(translationBO.get(language).getText(key).contains(key));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://example.org/open?id=abcd",
                "https://example.org/book.pdf",
                "DigitalMediaController/?id=not base64"
            })
    void removesALinkThatIsNotOneOfItsFiles(String uri) {
        int record = saveRecord(RecordDatabase.MAIN);
        add(record, uri);

        remove(record, uri);

        assertTrue(attachments(record).isEmpty());
    }

    @Test
    void aPrivateRecordNeedsItsOwnPermission() {
        int file = saveMedia("capa.jpg");
        String uri = uri(file, "capa.jpg");
        int record = saveRecord(RecordDatabase.PRIVATE);

        assertThrows(AuthorizationException.class, () -> add(record, uri));
        assertTrue(attachments(record).isEmpty());

        AuthorizationPoints privateCataloger =
                new AuthorizationPoints(
                        "single",
                        true,
                        true,
                        List.of(
                                "CATALOGING_BIBLIOGRAPHIC_SAVE",
                                "CATALOGING_BIBLIOGRAPHIC_PRIVATE_DATABASE_ACCESS"));
        biblioRecordBO.addAttachment(record, uri, NAME, 1, privateCataloger);

        assertThrows(AuthorizationException.class, () -> remove(record, uri));
        assertEquals(1, attachments(record).size());
        assertTrue(exists(file, "capa.jpg"));

        biblioRecordBO.removeAttachment(record, uri, NAME, 1, privateCataloger);
        assertFalse(exists(file, "capa.jpg"));
    }

    private void addAndRemove(String uri) {
        int record = saveRecord(RecordDatabase.MAIN);
        add(record, uri);
        remove(record, uri);

        assertTrue(attachments(record).isEmpty());
    }

    private void add(int record, String uri) {
        biblioRecordBO.addAttachment(record, uri, NAME, 1, CATALOGER);
    }

    private void remove(int record, String uri) {
        biblioRecordBO.removeAttachment(record, uri, NAME, 1, CATALOGER);
    }

    private List<RecordAttachmentDTO> attachments(int record) {
        return biblioRecordBO.get(record).getAttachments();
    }

    private boolean exists(int id, String name) {
        return digitalMediaDAO.find(id, name).isPresent();
    }

    private int saveRecord(RecordDatabase database) {
        RecordDTO record =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1822_HUMAN_READABLE_MARC);
        record.setRecordDatabase(database);
        biblioRecordBO.save(record);
        records.add(record);

        return record.getId();
    }

    private int saveMedia(String name) {
        byte[] content = {1};
        int id =
                digitalMediaDAO.save(
                        new MemoryFile(
                                name,
                                "image/jpeg",
                                content.length,
                                new ByteArrayInputStream(content)));
        media.add(id);

        return id;
    }

    private static String uri(int id, String name) {
        return "DigitalMediaController/?id=" + DigitalMediaEncodingUtil.getEncodedId(id, name);
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }

            statement.executeUpdate();
        }
    }
}
