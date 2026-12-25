package biblivre.administration.permissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import biblivre.login.LoginDTO;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PermissionDTOTest {

    @Test
    void toJSONObject_leavesOutPasswordSaltAndHashOfEmbeddedLogin() {
        LoginDTO login = new LoginDTO();

        login.setLogin("maria");
        login.setPasswordSalt(new byte[] {1, 2, 3});
        login.setSaltedPassword(new byte[] {4, 5, 6});

        PermissionDTO permission = new PermissionDTO();

        permission.setLogin(login);
        permission.setPermissions(List.of("CATALOGING_SEARCH"));

        JSONObject json = permission.toJSONObject();
        JSONObject loginJson = json.getJSONObject("login");

        assertEquals("maria", loginJson.getString("login"));
        assertEquals("CATALOGING_SEARCH", json.getJSONArray("permissions").getString(0));
        assertFalse(loginJson.has("passwordSalt"));
        assertFalse(loginJson.has("saltedPassword"));
    }
}
