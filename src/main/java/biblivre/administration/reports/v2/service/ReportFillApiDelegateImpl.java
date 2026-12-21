package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.security.ReportAccessGuard;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.utils.Constants;
import biblivre.digitalmedia.DigitalMediaEncodingUtil;
import biblivre.reports.generated.api.ReportFillApiDelegate;
import biblivre.reports.generated.api.model.RestReportFill;
import biblivre.reports.generated.api.model.RestReportFillRequest;
import java.net.URI;
import java.net.URISyntaxException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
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

    private static RestReportFill toRestReportFill(ReportFill reportFill)
            throws URISyntaxException {
        var restReportFill = new RestReportFill();

        restReportFill.setId(reportFill.getId());

        restReportFill.setReportTemplateId(reportFill.getReport().getId());

        String digitalMediaId =
                DigitalMediaEncodingUtil.getEncodedId(reportFill.getDigitalMediaId(), "report.pdf");

        String schema = reportFill.getReport().getSchema();

        if (StringUtils.isBlank(schema) || Constants.GLOBAL_SCHEMA.equals(schema)) {
            schema = SchemaThreadLocal.get();
        }

        if (StringUtils.isBlank(schema) || Constants.GLOBAL_SCHEMA.equals(schema)) {
            schema = Constants.SINGLE_SCHEMA;
        }

        restReportFill.setUri(new URI(schema + "/DigitalMediaController?id=" + digitalMediaId));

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
