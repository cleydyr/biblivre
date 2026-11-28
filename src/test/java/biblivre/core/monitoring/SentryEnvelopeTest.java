package biblivre.core.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SentryEnvelopeTest {

    static final String DSN = "https://key@example.org/1";

    static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    static String text(SentryEnvelope envelope) {
        return new String(envelope.toBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void parse_readsHeaderAndNewlineDelimitedItems() {
        String body = "{\"dsn\":\"" + DSN + "\"}\n{\"type\":\"event\"}\n{\"message\":\"boom\"}\n";

        SentryEnvelope envelope = SentryEnvelope.parse(bytes(body));

        assertEquals(DSN, envelope.dsn());
        assertEquals(body, text(envelope));
        assertTrue(envelope.withoutItemTypes(Set.of("event")).isEmpty());
    }

    @Test
    void parse_readsLengthPrefixedPayloadContainingNewlines() {
        String payload = "line1\nline2";
        String attachment =
                "{\"type\":\"attachment\",\"length\":" + payload.length() + "}\n" + payload + "\n";
        String event = "{\"type\":\"event\"}\n{}\n";
        String header = "{\"dsn\":\"" + DSN + "\"}\n";

        // The last item has no trailing newline; toBytes() adds one.
        SentryEnvelope envelope =
                SentryEnvelope.parse(bytes(header + attachment + event.stripTrailing()));

        assertEquals(header + attachment + event, text(envelope));
        // Reading "line2" as an item header would have failed to parse, so the
        // attachment payload was consumed by its length.
        assertEquals(header + event, text(envelope.withoutItemTypes(Set.of("attachment"))));
        assertEquals(header + attachment, text(envelope.withoutItemTypes(Set.of("event"))));
    }

    @Test
    void withoutItemTypes_dropsReplaysAndRoundTrips() {
        String body =
                "{\"dsn\":\""
                        + DSN
                        + "\"}\n"
                        + "{\"type\":\"replay_event\"}\n{}\n"
                        + "{\"type\":\"replay_recording\",\"length\":3}\nabc\n"
                        + "{\"type\":\"event\"}\n{\"a\":1}\n";

        SentryEnvelope filtered =
                SentryEnvelope.parse(bytes(body))
                        .withoutItemTypes(ClientErrorTunnelController.DROPPED_ITEM_TYPES);

        assertEquals(
                "{\"dsn\":\"" + DSN + "\"}\n{\"type\":\"event\"}\n{\"a\":1}\n",
                new String(filtered.toBytes(), StandardCharsets.UTF_8));
    }

    @Test
    void withoutItemTypes_canLeaveAnEmptyEnvelope() {
        SentryEnvelope envelope =
                SentryEnvelope.parse(bytes("{}\n{\"type\":\"replay_event\"}\n{}\n"))
                        .withoutItemTypes(Set.of("replay_event"));

        assertTrue(envelope.isEmpty());
    }

    @Test
    void parse_rejectsMalformedHeader() {
        assertThrows(IllegalArgumentException.class, () -> SentryEnvelope.parse(bytes("nope\n")));
    }

    @Test
    void parse_rejectsLengthBeyondBody() {
        assertThrows(
                IllegalArgumentException.class,
                () -> SentryEnvelope.parse(bytes("{}\n{\"type\":\"event\",\"length\":99}\n{}")));
    }
}
