package biblivre.digitalmedia;

import biblivre.core.AbstractDAO;
import biblivre.core.exceptions.DAOException;
import biblivre.core.utils.Constants;
import java.nio.charset.Charset;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.stereotype.Repository;

/** Finds what uses a media in the current library, which no foreign key records. */
@Repository
public class MediaReferenceDAO extends AbstractDAO {

    /** The charsets encoded ids were written in, as downloads accept them. */
    private static final List<Charset> CHARSETS =
            List.of(Constants.WINDOWS_CHARSET, Constants.DEFAULT_CHARSET);

    /** Links in records of every type and database, and readers' photos. */
    private static final String REFERENCES_QUERY =
            """
            SELECT value, NULL AS photo_id FROM record_data
            WHERE field = '856' AND subfield = 'u' AND value LIKE '%DigitalMediaController%'
            UNION ALL
            SELECT NULL, photo_id FROM users WHERE photo_id <> ''
            """;

    /** Whether a record's attachment or a reader's photo names this media. */
    public boolean isReferenced(int id, String name) {
        Pair<Integer, String> media = Pair.of(id, name);

        try (Connection con = datasource.getConnection();
                PreparedStatement pst = con.prepareStatement(REFERENCES_QUERY);
                ResultSet rs = pst.executeQuery()) {
            // Compared decoded, because the same id can be written in more than one way
            while (rs.next()) {
                if (rowNames(rs.getString("value"), rs.getString("photo_id"), media)) {
                    return true;
                }
            }

            return false;
        } catch (SQLException e) {
            throw new DAOException(e);
        }
    }

    /** A row holds either a record's link (value) or a reader's photo (photoId). */
    private static boolean rowNames(String uri, String photoId, Pair<Integer, String> media) {
        if (uri == null) {
            return names(photoId, media);
        }

        return DigitalMediaEncodingUtil.findEncodedId(uri)
                .filter(encodedId -> names(encodedId, media))
                .isPresent();
    }

    private static boolean names(String encodedId, Pair<Integer, String> media) {
        return CHARSETS.stream()
                .anyMatch(
                        charset ->
                                DigitalMediaEncodingUtil.decode(encodedId, charset)
                                        .filter(media::equals)
                                        .isPresent());
    }
}
