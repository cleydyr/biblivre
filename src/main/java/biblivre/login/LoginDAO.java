package biblivre.login;

import biblivre.circulation.user.UserDTO;
import java.util.List;

public interface LoginDAO {

    LoginDTO get(Integer loginId);

    LoginDTO login(String login, String password);

    boolean update(LoginDTO login);

    boolean updateEmployee(LoginDTO login);

    List<LoginDTO> listAdmins();

    /**
     * Stores a password that the login has to change before doing anything else, unless the login
     * no longer has the given hash.
     */
    boolean replacePassword(LoginDTO login, byte[] currentSaltedPassword);

    LoginDTO getByLogin(String loginName);

    boolean delete(UserDTO userDTO);

    boolean save(LoginDTO dto, UserDTO udto);

    LoginDTO login(String login, byte[] saltedPassword);
}
