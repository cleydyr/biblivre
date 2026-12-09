package biblivre.marc;

import org.json.JSONObject;

/**
 * A problem found in one line of human-readable MARC.
 *
 * @param line 1-based line number
 * @param from 0-based column where the problem starts in that line
 * @param to 0-based column just past where it ends
 * @param argument extra detail the message needs, such as the expected delimiter; may be null
 */
public record MarcDiagnostic(
        int line, int from, int to, Severity severity, Code code, String argument) {

    public enum Severity {
        /** The record cannot be converted or saved while this is there. */
        ERROR,
        /** The record is accepted, but this part is dropped or read differently. */
        WARNING
    }

    /** What went wrong; clients translate the code into a message. */
    public enum Code {
        LINE_IGNORED,
        INVALID_TAG,
        MISSING_TAG_SEPARATOR,
        EMPTY_LEADER,
        INVALID_LEADER_LENGTH,
        MISSING_INDICATORS,
        INVALID_INDICATOR,
        EMPTY_DATAFIELD,
        TEXT_BEFORE_SUBFIELD,
        MIXED_SUBFIELD_DELIMITER,
        EMPTY_SUBFIELD,
        INVALID_SUBFIELD_CODE
    }

    public JSONObject toJSONObject() {
        JSONObject json = new JSONObject();

        json.put("line", line);
        json.put("from", from);
        json.put("to", to);
        json.put("severity", severity.name().toLowerCase());
        json.put("code", code.name().toLowerCase());
        json.putOpt("argument", argument);

        return json;
    }
}
