package biblivre.login;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class LoginDTOTest {

    @Test
    void toJSONObject_leavesOutPasswordSaltAndHash() {
        LoginDTO login = new LoginDTO();

        login.setId(7);
        login.setLogin("maria");
        login.setName("Maria Silva");
        login.setEmployee(true);
        login.setPasswordSalt(new byte[] {1, 2, 3});
        login.setSaltedPassword(new byte[] {4, 5, 6});

        JSONObject json = login.toJSONObject();

        assertEquals(
                Set.of("id", "login", "name", "employee", "createdBy", "modifiedBy"),
                json.keySet());
        assertEquals(7, json.getInt("id"));
        assertEquals("maria", json.getString("login"));
        assertEquals("Maria Silva", json.getString("name"));
        assertEquals(true, json.getBoolean("employee"));
    }
}
