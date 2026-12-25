package biblivre.administration.reports.v2.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.core.auth.LoggedUserAuthorization;
import biblivre.core.properties.MenuPropertiesService;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportAccessGuardTest {

    private static ReportAccessGuard guard(boolean permitted, List<String> disabledMenus) {
        LoggedUserAuthorization authorization = mock(LoggedUserAuthorization.class);
        when(authorization.isAllowed("menu", "administration_custom_reports"))
                .thenReturn(permitted);

        MenuPropertiesService menus = new MenuPropertiesService();
        menus.setDisabled(disabledMenus);

        return new ReportAccessGuard(authorization, menus);
    }

    @Test
    void allowsUsersWithTheCustomReportsPermission() {
        assertTrue(guard(true, List.of()).isAllowed());
    }

    @Test
    void refusesUsersWithoutThePermission() {
        assertFalse(guard(false, List.of()).isAllowed());
    }

    @Test
    void refusesEveryoneWhenTheMenuIsDisabled() {
        assertFalse(guard(true, List.of("administration_custom_reports")).isAllowed());
    }
}
