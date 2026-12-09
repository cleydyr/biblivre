package biblivre.marc;

import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;

/**
 * Checks human-readable MARC line by line, the way {@link MarcUtils#marcToRecord} reads it, so an
 * editor can point at what the parser would reject or misread before the record is sent.
 *
 * <p>{@link MarcDiagnostic.Severity#ERROR} marks lines {@code marcToRecord} throws on, so a record
 * with errors cannot be converted or saved. {@link MarcDiagnostic.Severity#WARNING} marks lines it
 * accepts but drops or reads differently from what was typed.
 */
public final class HumanReadableMarcValidator {
    private static final int TAG_LENGTH = 3;
    private static final int LEADER_LENGTH = 24;
    private static final String LEADER_KEYWORD = "LEADER";

    private HumanReadableMarcValidator() {}

    public static List<MarcDiagnostic> validate(String marc) {
        List<MarcDiagnostic> diagnostics = new ArrayList<>();

        if (StringUtils.isBlank(marc)) {
            return diagnostics;
        }

        char splitter = MarcUtils.detectSplitter(marc);
        String[] lines = marc.split("\r\n|\r|\n", -1);

        for (int i = 0; i < lines.length; i++) {
            validateLine(lines[i], i + 1, splitter, diagnostics);
        }

        return diagnostics;
    }

    public static boolean hasErrors(List<MarcDiagnostic> diagnostics) {
        return diagnostics.stream().anyMatch(d -> d.severity() == MarcDiagnostic.Severity.ERROR);
    }

    private static void validateLine(
            String rawLine, int lineNumber, char splitter, List<MarcDiagnostic> diagnostics) {
        // The parser unescapes HTML entities before splitting lines; an entity never spans a line
        // break, so unescaping each line on its own reads the same text.
        String line = StringEscapeUtils.unescapeHtml4(rawLine);
        String trimmed = line.trim();

        if (trimmed.isEmpty()) {
            return;
        }

        // Columns are reported against the line as typed, so offsets skip leading blanks.
        int offset = rawLine.length() - StringUtils.stripStart(rawLine, null).length();
        LineReporter report = new LineReporter(lineNumber, offset, trimmed.length(), diagnostics);

        if (trimmed.length() <= TAG_LENGTH) {
            report.warning(MarcDiagnostic.Code.LINE_IGNORED, 0, trimmed.length());
            return;
        }

        if (trimmed.toUpperCase().startsWith(LEADER_KEYWORD)) {
            validateLeaderKeywordLine(trimmed, report);
            return;
        }

        String tag = trimmed.substring(0, TAG_LENGTH);

        if (!StringUtils.isNumeric(tag) && !"LDR".equalsIgnoreCase(tag)) {
            report.warning(MarcDiagnostic.Code.INVALID_TAG, 0, TAG_LENGTH);
            return;
        }

        if (!Character.isWhitespace(trimmed.charAt(TAG_LENGTH))) {
            report.warning(MarcDiagnostic.Code.MISSING_TAG_SEPARATOR, TAG_LENGTH, TAG_LENGTH + 1);
        }

        String value = trimmed.substring(TAG_LENGTH + 1);
        int valueStart = TAG_LENGTH + 1;

        if ("LDR".equalsIgnoreCase(tag) || "000".equals(tag)) {
            validateLeader(value, valueStart, report);
            return;
        }

        int numericTag = Integer.parseInt(tag);

        // 000 is read as the leader above; 001-009 are control fields, kept as typed.
        if (numericTag < 10) {
            return;
        }

        validateDataField(value, valueStart, splitter, report);
    }

    private static void validateLeaderKeywordLine(String trimmed, LineReporter report) {
        if (trimmed.length() <= LEADER_KEYWORD.length()) {
            report.error(MarcDiagnostic.Code.EMPTY_LEADER, 0, trimmed.length());
            return;
        }

        int valueStart = LEADER_KEYWORD.length() + 1;
        validateLeader(trimmed.substring(valueStart), valueStart, report);
    }

    private static void validateLeader(String value, int valueStart, LineReporter report) {
        if (value.length() != LEADER_LENGTH) {
            report.warning(
                    MarcDiagnostic.Code.INVALID_LEADER_LENGTH,
                    valueStart,
                    valueStart + value.length(),
                    value.length());
        }
    }

    private static void validateDataField(
            String value, int valueStart, char splitter, LineReporter report) {
        // setDataFields drops a data field that has no subfield data instead of throwing,
        // so a short value and a blank one are warnings: the line is accepted and discarded.
        if (value.length() < 2) {
            report.warning(
                    MarcDiagnostic.Code.MISSING_INDICATORS,
                    valueStart,
                    valueStart + value.length());
            return;
        }

        for (int i = 0; i < 2; i++) {
            char indicator = value.charAt(i);

            if (!isValidIndicator(indicator)) {
                report.warning(
                        MarcDiagnostic.Code.INVALID_INDICATOR, valueStart + i, valueStart + i + 1);
            }
        }

        String content = value.substring(2);
        int contentStart = valueStart + 2;

        if (StringUtils.isBlank(content)) {
            report.warning(MarcDiagnostic.Code.EMPTY_DATAFIELD, 0, valueStart + value.length());
            return;
        }

        // The parser trims the content before splitting it into subfields.
        int leading = content.length() - StringUtils.stripStart(content, null).length();
        String field = content.trim();
        int fieldStart = contentStart + leading;

        char otherSplitter = splitter == '|' ? '$' : '|';

        if (field.charAt(0) != splitter) {
            int end = field.indexOf(splitter);
            end = end < 0 ? field.length() : end;

            report.warning(
                    field.charAt(0) == otherSplitter
                            ? MarcDiagnostic.Code.MIXED_SUBFIELD_DELIMITER
                            : MarcDiagnostic.Code.TEXT_BEFORE_SUBFIELD,
                    fieldStart,
                    fieldStart + end,
                    String.valueOf(splitter));
        }

        // Every chunk after a delimiter is a subfield: its first character is the code.
        int pos = field.indexOf(splitter);

        while (pos >= 0) {
            int start = pos + 1;
            int next = field.indexOf(splitter, start);
            int end = next < 0 ? field.length() : next;
            String chunk = field.substring(start, end);

            if (StringUtils.isBlank(chunk)) {
                // The parser drops it.
                report.warning(
                        MarcDiagnostic.Code.EMPTY_SUBFIELD, fieldStart + pos, fieldStart + end);
            } else if (!isValidSubfieldCode(chunk.charAt(0))) {
                report.warning(
                        MarcDiagnostic.Code.INVALID_SUBFIELD_CODE,
                        fieldStart + pos,
                        fieldStart + start + 1);
            }

            pos = next;
        }
    }

    private static boolean isValidIndicator(char indicator) {
        return indicator == ' '
                || indicator == MarcConstants.NO_INDICATOR
                || indicator == '#'
                || (indicator >= '0' && indicator <= '9');
    }

    private static boolean isValidSubfieldCode(char code) {
        return (code >= 'a' && code <= 'z') || (code >= '0' && code <= '9');
    }

    /** Turns columns in the trimmed line into columns in the line as typed. */
    private record LineReporter(
            int line, int offset, int lineLength, List<MarcDiagnostic> diagnostics) {
        void error(MarcDiagnostic.Code code, int from, int to, Object... args) {
            add(MarcDiagnostic.Severity.ERROR, code, from, to, args);
        }

        void warning(MarcDiagnostic.Code code, int from, int to, Object... args) {
            add(MarcDiagnostic.Severity.WARNING, code, from, to, args);
        }

        private void add(
                MarcDiagnostic.Severity severity,
                MarcDiagnostic.Code code,
                int from,
                int to,
                Object... args) {
            // An empty range still needs a visible mark, so it widens to one character
            // where the line allows.
            int end = Math.max(to, Math.min(from + 1, lineLength));

            diagnostics.add(
                    new MarcDiagnostic(
                            line,
                            offset + from,
                            offset + end,
                            severity,
                            code,
                            args.length == 0 ? null : String.valueOf(args[0])));
        }
    }
}
