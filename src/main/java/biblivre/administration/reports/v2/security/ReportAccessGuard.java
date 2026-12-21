package biblivre.administration.reports.v2.security;

import biblivre.core.auth.LoggedUserAuthorization;
import biblivre.core.properties.MenuPropertiesService;
import org.springframework.stereotype.Component;

/**
 * Decides whether the current request may use custom reports.
 *
 * <p>Uploading a template means choosing the SQL the server runs, so the REST endpoints require the
 * same permission as the custom reports menu ({@code ADMINISTRATION_REPORTS}) in the library the
 * request is bound to, and the menu must not be disabled. Being authenticated is not enough.
 *
 * <p>The permission is read from the library-scoped session attributes the legacy login writes, so
 * a session logged in to one library has no access in another, and logging out removes it.
 */
@Component
public class ReportAccessGuard {
    static final String MENU_ITEM = "administration_custom_reports";

    private final LoggedUserAuthorization loggedUserAuthorization;

    private final MenuPropertiesService menuPropertiesService;

    public ReportAccessGuard(
            LoggedUserAuthorization loggedUserAuthorization,
            MenuPropertiesService menuPropertiesService) {
        this.loggedUserAuthorization = loggedUserAuthorization;
        this.menuPropertiesService = menuPropertiesService;
    }

    public boolean isAllowed() {
        return menuPropertiesService.isEnabled(MENU_ITEM)
                && loggedUserAuthorization.isAllowed("menu", MENU_ITEM);
    }
}
