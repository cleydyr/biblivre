package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.security.ReportAccessGuard;
import biblivre.reports.generated.api.ReportFillApiDelegate;
import biblivre.reports.generated.api.model.RestReportFill;
import biblivre.reports.generated.api.model.RestReportFillRequest;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class ReportFillApiDelegateImpl implements ReportFillApiDelegate {
    private ReportFillService reportService;

    private ReportAccessGuard reportAccessGuard;

    @Override
    public ResponseEntity<RestReportFill> createReportFill(
            RestReportFillRequest restReportFillRequest) {
        if (!reportAccessGuard.isAllowed()) {
            return ReportApiResponses.forbidden();
        }

        var reportTemplateId = restReportFillRequest.getReportTemplateId();

        var fillParameters = restReportFillRequest.getParameters();

        try {
            var reportFill = reportService.createReportFill(reportTemplateId, fillParameters);

            return ResponseEntity.ok(toRestReportFill(reportFill));
        } catch (ReportException e) {
            log.warn("Failed to fill report template {}", reportTemplateId, e);
            return ReportApiResponses.badRequest(e.getMessage());
        } catch (Exception e) {
            log.error("Failed to fill report template {}", reportTemplateId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @Override
    public ResponseEntity<Resource> downloadReportFill(Long reportFillId) {
        if (!reportAccessGuard.isAllowed()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            Optional<byte[]> pdf = reportService.getReportFillPdf(reportFillId);

            if (pdf.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename("relatorio-" + reportFillId + ".pdf")
                                    .build()
                                    .toString())
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .body(new ByteArrayResource(pdf.get()));
        } catch (ReportException e) {
            log.error("Failed to load report fill {}", reportFillId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private static RestReportFill toRestReportFill(ReportFill reportFill) {
        var restReportFill = new RestReportFill();

        restReportFill.setId(reportFill.getId());

        restReportFill.setReportTemplateId(reportFill.getReport().getId());

        restReportFill.setParameters(
                reportFill.getFillParameters() == null ? Map.of() : reportFill.getFillParameters());

        restReportFill.setUri(URI.create("api/v2/report_fill/" + reportFill.getId() + "/pdf"));

        return restReportFill;
    }

    @Autowired
    public void setReportService(ReportFillService reportService) {
        this.reportService = reportService;
    }

    @Autowired
    public void setReportAccessGuard(ReportAccessGuard reportAccessGuard) {
        this.reportAccessGuard = reportAccessGuard;
    }
}
