package biblivre.administration.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.administration.reports.dto.BaseReportDto;
import biblivre.core.translations.TranslationDTO;
import biblivre.core.translations.TranslationsMap;
import biblivre.core.utils.Constants;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Document;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class BaseBiblivreReportTimeZoneTest {

    private static final Instant GENERATED_AT = Instant.parse("2026-12-06T02:30:00Z");
    private static final String PATTERN = "dd/MM/yyyy HH:mm";

    @Test
    void printedClockUsesTheConfiguredZoneAndPeriodBoundsStayInTheServerZone() throws Exception {
        ZoneId reportZone = ZoneId.of("America/Sao_Paulo");
        if (reportZone.equals(ZoneId.systemDefault())) {
            reportZone = ZoneId.of("Pacific/Kiritimati");
        }

        Date periodStart = Date.from(Instant.parse("2026-12-06T00:00:00Z"));
        String printedClock =
                new LegacyReportDateTimes(reportZone)
                        .formatDateTime(Date.from(GENERATED_AT), PATTERN);
        String periodInServerZone = new SimpleDateFormat(PATTERN).format(periodStart);
        String periodInReportZone =
                new LegacyReportDateTimes(reportZone).formatDateTime(periodStart, PATTERN);

        ProbeReport report = new ProbeReport();
        report.setReportDateTimes(
                new LegacyReportDateTimes(reportZone, Clock.fixed(GENERATED_AT, reportZone)));
        report.setI18n(translations());

        ReportsDTO dto = new ReportsDTO();
        dto.setType(ReportType.SUMMARY);
        dto.setInitialDate(periodStart);

        biblivre.core.file.DiskFile file = report.generateReport(dto, translations());
        try {
            assertTrue(file.getName().startsWith("rp02_" + expectedFileSuffix(reportZone)));
            assertEquals(periodInServerZone, report.formattedPeriod);
            assertNotEquals(periodInReportZone, report.formattedPeriod);
            assertTrue(pdfText(file).contains(printedClock));
        } finally {
            file.delete();
        }
    }

    private static String expectedFileSuffix(ZoneId reportZone) {
        return new LegacyReportDateTimes(reportZone).fileNameSuffix(Date.from(GENERATED_AT));
    }

    private static String pdfText(biblivre.core.file.DiskFile file) throws IOException {
        try (InputStream input = file.openStream();
                PdfReader reader = new PdfReader(input)) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }

    private static TranslationsMap translations() {
        TranslationsMap map = new TranslationsMap(Constants.GLOBAL_SCHEMA, "pt-BR", 8, null);
        map.put("format.datetime", translation(PATTERN));
        map.put("administration.reports.biblivre_report_header", translation("Biblivre"));
        return map;
    }

    private static TranslationDTO translation(String text) {
        TranslationDTO dto = new TranslationDTO();
        dto.setText(text);
        return dto;
    }

    private static final class ProbeReport extends BaseBiblivreReport {
        private String formattedPeriod;

        @Override
        protected BaseReportDto getReportData(ReportsDTO dto) {
            formattedPeriod = dateFormat.format(dto.getInitialDate());
            return new BaseReportDto() {};
        }

        @Override
        protected void generateReportBody(Document document, BaseReportDto reportData) {
            document.add(new Paragraph("probe"));
        }

        @Override
        public ReportType getReportType() {
            return ReportType.SUMMARY;
        }
    }
}
