package biblivre.administration.reports.v2.service;

import static biblivre.administration.reports.v2.service.ReportApiDelegateImplTest.allowing;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.reports.generated.api.model.RestReportFill;
import biblivre.reports.generated.api.model.RestReportFillRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ReportFillApiDelegateImplTest {

    private static RestReportFillRequest request() {
        RestReportFillRequest request = new RestReportFillRequest();
        request.setReportTemplateId(42L);
        request.setParameters(Map.of("dataInicio", "2024-01-01"));
        return request;
    }

    private static ReportFillApiDelegateImpl delegate(
            ReportFillService reportFillService, boolean allowed) {
        ReportFillApiDelegateImpl delegate = new ReportFillApiDelegateImpl();
        delegate.setReportService(reportFillService);
        delegate.setReportAccessGuard(allowing(allowed));
        return delegate;
    }

    @Test
    void createReportFill_includesSchemaInDownloadUri() throws Exception {
        Report report =
                new Report(42, "Test report", "Description", List.of(), List.of(), "single", 99);
        ReportFill reportFill = new ReportFill(1, Map.of("dataInicio", "2024-01-01"), report, 7);

        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.createReportFill(anyLong(), anyMap())).thenReturn(reportFill);

        ResponseEntity<RestReportFill> response =
                delegate(reportFillService, true).createReportFill(request());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(
                "single/DigitalMediaController?id=NzpyZXBvcnQucGRm",
                response.getBody().getUri().toString());
    }

    @Test
    void createReportFill_returnsTheReasonOfAFailure() throws Exception {
        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.createReportFill(anyLong(), anyMap()))
                .thenThrow(new ReportException("Modelo de relatório não encontrado."));

        ResponseEntity<RestReportFill> response =
                delegate(reportFillService, true).createReportFill(request());

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void endpointsAreForbiddenWithoutTheReportsPermission() {
        ReportFillService reportFillService = mock(ReportFillService.class);
        ReportFillApiDelegateImpl delegate = delegate(reportFillService, false);

        assertEquals(HttpStatus.FORBIDDEN, delegate.createReportFill(request()).getStatusCode());

        verifyNoInteractions(reportFillService);
    }
}
