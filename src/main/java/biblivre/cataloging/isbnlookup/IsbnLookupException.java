package biblivre.cataloging.isbnlookup;

public class IsbnLookupException extends RuntimeException {
    public enum Reason {
        DISABLED,
        INVALID_ISBN,
        NOT_FOUND,
        /** The provider could not be reached, timed out, or answered with an error. */
        UPSTREAM_ERROR,
        /**
         * The provider refused the request because of its credentials or their restrictions (for
         * example a Google API key limited to other IP addresses). Retrying will not help until the
         * server's configuration changes.
         */
        PROVIDER_REJECTED
    }

    private final Reason reason;

    public IsbnLookupException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public IsbnLookupException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
