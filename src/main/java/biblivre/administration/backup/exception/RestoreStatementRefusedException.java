package biblivre.administration.backup.exception;

/** A backup file holds SQL that a Biblivre backup never has, so it was not run. */
public class RestoreStatementRefusedException extends RestoreException {
    public RestoreStatementRefusedException(String message) {
        super(message);
    }
}
