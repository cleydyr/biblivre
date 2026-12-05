package biblivre.core.enums;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Time zones offered when configuring the clock printed on reports. Any other valid IANA id can
 * still be stored; {@link #resolve(String)} accepts it. Blank or unknown values fall back to {@link
 * #AMERICA_SAO_PAULO}.
 */
public enum ReportTimeZone {
    AMERICA_SAO_PAULO("America/Sao_Paulo"),
    AMERICA_MANAUS("America/Manaus"),
    AMERICA_RIO_BRANCO("America/Rio_Branco"),
    AMERICA_NORONHA("America/Noronha"),
    UTC("UTC");

    public static final ReportTimeZone DEFAULT = AMERICA_SAO_PAULO;

    private final String zoneId;

    ReportTimeZone(String zoneId) {
        this.zoneId = zoneId;
    }

    public String getZoneId() {
        return zoneId;
    }

    public ZoneId toZoneId() {
        return ZoneId.of(zoneId);
    }

    public static boolean isValid(String configured) {
        if (configured == null || configured.isBlank()) {
            return false;
        }

        try {
            ZoneId.of(configured.trim());
            return true;
        } catch (DateTimeException exception) {
            return false;
        }
    }

    /** Blank or invalid ids use {@link #DEFAULT} (Brasília, {@code America/Sao_Paulo}). */
    public static ZoneId resolve(String configured) {
        if (!isValid(configured)) {
            return DEFAULT.toZoneId();
        }

        return ZoneId.of(configured.trim());
    }
}
