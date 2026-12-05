/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.administration.reports;

import biblivre.administration.reports.dto.BaseReportDto;
import biblivre.core.enums.ReportTimeZone;
import biblivre.core.file.DiskFile;
import biblivre.core.translations.TranslationsMap;
import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.TimeZone;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.ExceptionConverter;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.beans.factory.annotation.Autowired;

@Slf4j
public abstract class BaseBiblivreReport extends PdfPageEventHelper implements IBiblivreReport {

    protected static final Float HEADER_BORDER_WIDTH = 0.8f;
    protected static final Color HEADER_BG_COLOR = new Color(239, 239, 239);
    protected static final Font SMALL_FONT;
    protected static final Font TEXT_FONT;
    protected static final Font BOLD_FONT;
    protected static final Font HEADER_FONT;
    protected static final Font FOOTER_FONT;

    protected TranslationsMap i18n;
    private PdfWriter writer;
    private Date generationDate;
    protected DateFormat dateFormat;
    private DateFormat generationDateFormat;
    private ReportClock reportClock;

    static {
        try {
            SMALL_FONT = getFont(8);

            TEXT_FONT = getFont(10);

            BOLD_FONT = getFont(8, Font.BOLD);

            HEADER_FONT = getFont(10, Font.BOLD);

            FOOTER_FONT = getFont(8, Font.BOLD);
        } catch (IOException e) {
            log.error("Can't load fonts", e);

            throw new Error();
        }
    }

    @Override
    public DiskFile generateReport(ReportsDTO dto, TranslationsMap i18n) {
        this.i18n = i18n;
        this.generationDate = new Date();
        prepareFormats();
        BaseReportDto reportData = getReportData(dto);
        String fileName = this.getFileName(dto);
        return generateReportFile(reportData, fileName);
    }

    protected abstract BaseReportDto getReportData(ReportsDTO dto);

    protected DiskFile generateReportFile(BaseReportDto reportData, String fileName) {
        Document document = new Document(PageSize.A4);
        DiskFile report;

        try {
            File file = File.createTempFile(fileName, ".pdf");

            try (OutputStream out = Files.newOutputStream(file.toPath())) {
                this.writer = PdfWriter.getInstance(document, out);
                this.writer.setPageEvent(this);
                this.writer.setFullCompression();

                document.open();

                generateReportBody(document, reportData);

                this.writer.flush();

                document.close();

                report = new DiskFile(file, "application/pdf");

                report.setName(file.getName());
            }
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return null;
        }

        return report;
    }

    private String getFileName(ReportsDTO dto) {
        String reportName = dto.getType().getName();
        ZonedDateTime now = ZonedDateTime.now(reportTimeZone().toZoneId());
        int day = now.getDayOfMonth();
        int month = now.getMonthValue();
        int hour = now.getHour();
        int minute = now.getMinute();
        int second = now.getSecond();
        return reportName + day + month + hour + minute + "_" + second;
    }

    /**
     * {@link #dateFormat} stays in the JVM zone because several reports pass it to SQL {@code
     * to_date}. The clock printed on the page uses {@link #generationDateFormat}.
     */
    protected void prepareFormats() {
        String pattern = this.getText("format.datetime");
        this.dateFormat = new SimpleDateFormat(pattern);
        this.generationDateFormat = new SimpleDateFormat(pattern);
        this.generationDateFormat.setTimeZone(reportTimeZone());
    }

    protected final String formatGenerationTimestamp(Date instant) {
        return this.generationDateFormat.format(instant);
    }

    private TimeZone reportTimeZone() {
        if (this.reportClock == null) {
            return TimeZone.getTimeZone(ReportTimeZone.DEFAULT.toZoneId());
        }

        return this.reportClock.timeZone();
    }

    protected abstract void generateReportBody(Document document, BaseReportDto reportData);

    public final void setI18n(TranslationsMap i18n) {
        this.i18n = i18n;
    }

    protected final String getText(String key) {
        String[] params = key.split(":");

        if (params.length == 1) {
            return this.i18n.getText(key);
        }

        String text = this.i18n.getText(params[0]);
        for (int i = 1; i < params.length; i++) {
            String replacement = params[i];
            text = text.replace("{" + (i - 1) + "}", replacement);
        }
        return text;
    }

    @Override
    public void onEndPage(PdfWriter writer, Document document) {
        try {
            Rectangle page = document.getPageSize();

            PdfPTable head = new PdfPTable(1);
            PdfPCell cell =
                    new PdfPCell(
                            new Paragraph(
                                    this.getText("administration.reports.biblivre_report_header")));
            cell.setHorizontalAlignment(Element.ALIGN_LEFT);
            cell.setVerticalAlignment(Element.ALIGN_CENTER);
            cell.setBorder(Rectangle.BOTTOM);
            head.addCell(cell);
            head.setTotalWidth((page.getWidth() / 2) - document.leftMargin());
            head.writeSelectedRows(
                    0,
                    -1,
                    document.leftMargin(),
                    page.getHeight() - document.topMargin() + head.getTotalHeight(),
                    writer.getDirectContent());

            PdfPTable date = new PdfPTable(1);
            PdfPCell dateCell =
                    new PdfPCell(
                            new Paragraph(this.formatGenerationTimestamp(this.generationDate)));
            dateCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            dateCell.setVerticalAlignment(Element.ALIGN_CENTER);
            dateCell.setBorder(Rectangle.BOTTOM);
            date.addCell(dateCell);
            date.setTotalWidth((page.getWidth() / 2) - document.rightMargin());
            date.writeSelectedRows(
                    0,
                    -1,
                    (page.getWidth() / 2),
                    page.getHeight() - document.topMargin() + head.getTotalHeight(),
                    writer.getDirectContent());

            PdfPTable foot = new PdfPTable(1);
            Chunk pageNumber = new Chunk(String.valueOf(document.getPageNumber()));
            pageNumber.setFont(FOOTER_FONT);
            cell = new PdfPCell(new Paragraph(pageNumber));
            cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            cell.setVerticalAlignment(Element.ALIGN_CENTER);
            cell.setBorder(Rectangle.TOP);
            foot.addCell(cell);
            foot.setTotalWidth(page.getWidth() - document.leftMargin() - document.rightMargin());
            foot.writeSelectedRows(
                    0,
                    -1,
                    document.leftMargin(),
                    document.bottomMargin(),
                    writer.getDirectContent());
        } catch (Exception e) {
            throw new ExceptionConverter(e);
        }
    }

    protected Chunk getNormalChunk(String text) {
        Chunk chunk = new Chunk(StringUtils.defaultIfEmpty(text, ""));
        chunk.setFont(TEXT_FONT);
        return chunk;
    }

    protected Chunk getBoldChunk(String text) {
        Chunk chunk = new Chunk(StringUtils.defaultIfEmpty(text, ""));
        chunk.setFont(BOLD_FONT);
        return chunk;
    }

    protected Chunk getSmallFontChunk(String text) {
        Chunk chunk = new Chunk(StringUtils.defaultIfEmpty(text, ""));
        chunk.setFont(SMALL_FONT);
        return chunk;
    }

    protected Chunk getHeaderChunk(String text) {
        Chunk chunk = new Chunk(StringUtils.defaultIfEmpty(text, ""));
        chunk.setFont(HEADER_FONT);
        return chunk;
    }

    protected PdfWriter getWriter() {
        return this.writer;
    }

    private static Font getFont(int size, int style) throws IOException {
        Font font = getFont(size);

        font.setStyle(style);

        return font;
    }

    private static Font getFont(int size) throws IOException {
        BaseFont baseFont = BaseFont.createFont();

        return new Font(baseFont, size);
    }

    @Autowired
    public void setReportClock(ReportClock reportClock) {
        this.reportClock = reportClock;
    }
}
