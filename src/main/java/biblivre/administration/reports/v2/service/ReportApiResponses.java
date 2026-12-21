package biblivre.administration.reports.v2.service;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Error bodies of the report endpoints, shaped like the spec's {@code ApiError} responses. */
final class ReportApiResponses {
    static final String FORBIDDEN_MESSAGE =
            "Você não tem permissão para usar relatórios personalizados nesta biblioteca.";

    private ReportApiResponses() {}

    static <T> ResponseEntity<T> forbidden() {
        return error(HttpStatus.FORBIDDEN, FORBIDDEN_MESSAGE);
    }

    static <T> ResponseEntity<T> badRequest(String message) {
        return error(HttpStatus.BAD_REQUEST, message);
    }

    @SuppressWarnings("unchecked")
    private static <T> ResponseEntity<T> error(HttpStatus status, String message) {
        return (ResponseEntity<T>)
                ResponseEntity.status(status)
                        .body(Map.of("statusCode", status.value(), "message", message));
    }
}
