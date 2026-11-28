package biblivre.login;

import biblivre.core.SchemaThreadLocal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;

/**
 * Where the logged-in user lives: a {@link LoginDTO} in the HTTP session under a key scoped by
 * schema ({@code <schema>.logged_user}), so one browser can be logged in to several libraries.
 */
public final class LoggedUser {

    /** Session attribute name, before schema scoping. Set by the login handler. */
    public static final String SESSION_ATTRIBUTE = "logged_user";

    private LoggedUser() {}

    /** The session attribute that holds the logged-in user of {@code schema}. */
    public static String attributeName(String schema) {
        return schema + "." + SESSION_ATTRIBUTE;
    }

    /** The user logged in to {@code schema} in {@code session}; empty if either is null. */
    public static Optional<LoginDTO> find(HttpSession session, String schema) {
        if (session == null || schema == null) {
            return Optional.empty();
        }

        return session.getAttribute(attributeName(schema)) instanceof LoginDTO login
                ? Optional.of(login)
                : Optional.empty();
    }

    /**
     * The user logged in to the current request's schema. Never creates a session, so it is safe
     * for anonymous requests.
     */
    public static Optional<LoginDTO> find(HttpServletRequest request) {
        return find(request.getSession(false), SchemaThreadLocal.get());
    }
}
