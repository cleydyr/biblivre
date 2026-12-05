package biblivre.core.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ReportTimeZoneTest {

    @Test
    void resolve_usesBrasiliaWhenUnsetOrUnknown() {
        assertEquals(ZoneId.of("America/Sao_Paulo"), ReportTimeZone.resolve(null));
        assertEquals(ZoneId.of("America/Sao_Paulo"), ReportTimeZone.resolve("  "));
        assertEquals(ZoneId.of("America/Sao_Paulo"), ReportTimeZone.resolve("Mars/Olympus"));
    }

    @Test
    void resolve_acceptsConfiguredIanaId() {
        assertEquals(ZoneId.of("America/Manaus"), ReportTimeZone.resolve(" America/Manaus "));
        assertEquals(ZoneId.of("UTC"), ReportTimeZone.resolve("UTC"));
    }

    @Test
    void isValid_rejectsBlankAndUnknownIds() {
        assertFalse(ReportTimeZone.isValid(null));
        assertFalse(ReportTimeZone.isValid(""));
        assertFalse(ReportTimeZone.isValid("Mars/Olympus"));
        assertTrue(ReportTimeZone.isValid("America/Sao_Paulo"));
    }
}
