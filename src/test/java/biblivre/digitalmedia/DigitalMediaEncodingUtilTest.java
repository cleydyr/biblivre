package biblivre.digitalmedia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DigitalMediaEncodingUtilTest {
    @ParameterizedTest
    @ValueSource(
            strings = {
                "DigitalMediaController/?id=MTph+w==",
                "/biblivre3/DigitalMediaController/?id=MTph+w==",
                "DigitalMediaController/?id=MTph%2Bw%3D%3D",
                "DigitalMediaController?x=1&id=MTph+w==&y=2#top",
                "DigitalMediaController/?id=MTph+w==&id=other"
            })
    void findsTheIdOfAMediaLink(String uri) {
        assertEquals(Optional.of("MTph+w=="), DigitalMediaEncodingUtil.findEncodedId(uri));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "https://example.org/open?id=MTphLnBkZg==",
                "https://example.org/?id=MTphLnBkZg==&from=DigitalMediaController",
                "DigitalMediaController/?grid=MTphLnBkZg==",
                "DigitalMediaController/?id=%zz"
            })
    void ignoresOtherLinks(String uri) {
        assertTrue(DigitalMediaEncodingUtil.findEncodedId(uri).isEmpty());
    }

    /** Not base64, no name, and a number too large for an id. */
    @ParameterizedTest
    @ValueSource(strings = {"***", "MTI=", "OTk5OTk5OTk5OTk6YQ=="})
    void decodesNothingFromAMalformedId(String id) {
        assertTrue(DigitalMediaEncodingUtil.decode(id, StandardCharsets.UTF_8).isEmpty());
    }
}
