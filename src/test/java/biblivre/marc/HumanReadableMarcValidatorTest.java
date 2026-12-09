package biblivre.marc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.marc.MarcDiagnostic.Code;
import biblivre.marc.MarcDiagnostic.Severity;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HumanReadableMarcValidatorTest {

    @Test
    void validRecord_hasNoDiagnostics() {
        String marc =
                """
                000 00000cam a2200000 a 4500
                001 0000001
                100 1_|aAssis, Machado de
                245 10|aDom Casmurro /|cMachado de Assis.
                """;

        assertEquals(List.of(), HumanReadableMarcValidator.validate(marc));
    }

    @Test
    void blankInput_hasNoDiagnostics() {
        assertEquals(List.of(), HumanReadableMarcValidator.validate(""));
        assertEquals(List.of(), HumanReadableMarcValidator.validate(null));
    }

    @Test
    void missingIndicators_warnsThatTheLineIsDropped() {
        List<MarcDiagnostic> diagnostics =
                HumanReadableMarcValidator.validate("245 10|aTitle\n  650 1\n");

        assertEquals(1, diagnostics.size());

        MarcDiagnostic diagnostic = diagnostics.get(0);

        assertEquals(2, diagnostic.line());
        assertEquals(Severity.WARNING, diagnostic.severity());
        assertEquals(Code.MISSING_INDICATORS, diagnostic.code());
        // Columns count the leading blanks as typed.
        assertEquals(6, diagnostic.from());
        assertEquals(7, diagnostic.to());
    }

    @Test
    void datafieldWithoutContent_warnsThatTheFieldIsDropped() {
        List<MarcDiagnostic> diagnostics = HumanReadableMarcValidator.validate("245 10");

        assertEquals(1, diagnostics.size());
        assertEquals(Code.EMPTY_DATAFIELD, diagnostics.get(0).code());
        assertEquals(Severity.WARNING, diagnostics.get(0).severity());
    }

    @Test
    void leaderKeywordWithoutValue_isAnError() {
        assertCodes("LEADER", Code.EMPTY_LEADER);
    }

    @Test
    void warnings_pointAtWhatTheParserDropsOrMisreads() {
        assertCodes("24", Code.LINE_IGNORED);
        assertCodes("ABC 10|aTitle", Code.INVALID_TAG);
        assertCodes(
                "24510|aTitle",
                Code.MISSING_TAG_SEPARATOR,
                Code.INVALID_INDICATOR,
                Code.TEXT_BEFORE_SUBFIELD);
        assertCodes("000 too short", Code.INVALID_LEADER_LENGTH);
        assertCodes("245 x0|aTitle", Code.INVALID_INDICATOR);
        assertCodes("245 10Title|bRest", Code.TEXT_BEFORE_SUBFIELD);
        assertCodes("245 10|aTitle||bRest", Code.EMPTY_SUBFIELD);
        assertCodes("245 10|aTitle|", Code.EMPTY_SUBFIELD);
        assertCodes("245 10|ATitle", Code.INVALID_SUBFIELD_CODE);
        assertCodes("245 10|aTitle\n650 _4$aSubject", Code.MIXED_SUBFIELD_DELIMITER);
    }

    @Test
    void warning_columnsCoverTheOffendingText() {
        MarcDiagnostic diagnostic = HumanReadableMarcValidator.validate("245 10Title|bRest").get(0);

        assertEquals(6, diagnostic.from());
        assertEquals(11, diagnostic.to());
        assertEquals("|", diagnostic.argument());
    }

    /** An error is reported exactly when the parser would fail on the record. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "245 10|aTitle",
                "245 1",
                "245 10",
                "245 10   ",
                "LEADER",
                "LEADER 00000cam a2200000 a 4500",
                "LDR 00000cam a2200000 a 4500",
                "000 bad",
                "24",
                "ABC 10|aTitle",
                "24510|aTitle",
                "245 10Title",
                "245 10|aTitle||",
                "245 10$aTitle\n650 _4|aSubject",
                "001 123",
                "245 10&amp;|aTitle",
            })
    void errorsMatchParserFailures(String marc) {
        boolean hasErrors =
                HumanReadableMarcValidator.hasErrors(HumanReadableMarcValidator.validate(marc));

        if (hasErrors) {
            assertThrows(
                    RuntimeException.class,
                    () -> MarcUtils.marcToRecord(marc, MaterialType.BOOK, RecordStatus.NEW));
        } else {
            assertDoesNotThrow(
                    () -> MarcUtils.marcToRecord(marc, MaterialType.BOOK, RecordStatus.NEW));
        }
    }

    private static void assertCodes(String marc, Code... expected) {
        List<Code> codes =
                HumanReadableMarcValidator.validate(marc).stream()
                        .map(MarcDiagnostic::code)
                        .toList();

        assertEquals(List.of(expected), codes, () -> "diagnostics for: " + marc);
        assertTrue(
                HumanReadableMarcValidator.validate(marc).stream().allMatch(d -> d.from() < d.to()),
                "every diagnostic covers at least one character");
    }
}
