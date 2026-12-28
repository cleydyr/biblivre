package biblivre.digitalmedia;

import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Base64.Encoder;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;

public class DigitalMediaEncodingUtil {
    private static final Pattern MEDIA_URI =
            Pattern.compile("DigitalMediaController[^?#]*\\?(?:[^#]*&)?id=([^&#]*)");

    /** The encoded id in a link to this application's media, or empty for any other link. */
    public static Optional<String> findEncodedId(String uri) {
        Matcher matcher = MEDIA_URI.matcher(uri);

        if (!matcher.find()) {
            return Optional.empty();
        }

        // Base64 has a plus sign of its own, which URLDecoder would take for a space
        String encodedId = matcher.group(1).replace("+", "%2B");

        try {
            return Optional.of(URLDecoder.decode(encodedId, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static String getEncodedId(long id, String name) {
        if (name == null) {
            throw new IllegalArgumentException("name can't be null");
        }

        String composedName = String.valueOf(id) + ':' + name;

        Encoder encoder = Base64.getEncoder();

        String encodedId = new String(encoder.encode(composedName.getBytes()));

        return encodedId.replaceAll("\\\\", "_");
    }

    public static Optional<Pair<Integer, String>> decode(String id, Charset charset) {
        Base64.Decoder decoder = Base64.getDecoder();

        String decodedId;

        try {
            decodedId = new String(decoder.decode(id), charset);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        String[] splitId = decodedId.split(":");

        if (splitId.length != 2
                || !StringUtils.isNumeric(splitId[0])
                || StringUtils.isBlank(splitId[1])) {
            return Optional.empty();
        }

        try {
            return Optional.of(Pair.of(Integer.parseInt(splitId[0]), splitId[1]));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
