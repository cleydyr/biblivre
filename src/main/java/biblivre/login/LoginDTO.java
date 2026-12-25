/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.login;

import biblivre.core.AbstractDTO;
import java.io.Serial;
import org.apache.commons.lang3.StringUtils;
import org.json.JSONObject;

public class LoginDTO extends AbstractDTO {
    @Serial private static final long serialVersionUID = 1L;

    private int id;
    private String login;
    private String encPassword;
    private boolean employee;
    private byte[] passwordSalt;
    private byte[] saltedPassword;

    /** The salted password was derived from the SHA-1 of the password, not from the password. */
    private boolean legacyPassword;

    private boolean admin;

    /** The password was given to the user, who has to replace it before doing anything else. */
    private boolean passwordChangeRequired;

    private transient String name;

    public int getId() {
        return this.id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return this.name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFirstName() {
        String name = StringUtils.defaultString(this.getName()).trim();

        String[] split = name.split(" ");
        return split[0];
    }

    public String getLogin() {
        return this.login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public boolean isEmployee() {
        return this.employee;
    }

    public void setEmployee(boolean employee) {
        this.employee = employee;
    }

    public boolean isLegacyPassword() {
        return this.legacyPassword;
    }

    public void setLegacyPassword(boolean legacyPassword) {
        this.legacyPassword = legacyPassword;
    }

    public boolean isAdmin() {
        return this.admin;
    }

    public void setAdmin(boolean admin) {
        this.admin = admin;
    }

    public boolean isPasswordChangeRequired() {
        return this.passwordChangeRequired;
    }

    public void setPasswordChangeRequired(boolean passwordChangeRequired) {
        this.passwordChangeRequired = passwordChangeRequired;
    }

    @Override
    public JSONObject toJSONObject() {
        JSONObject json = super.toJSONObject();

        json.putOpt("employee", isEmployee());

        // Credentials must never leave the server
        json.remove("passwordSalt");
        json.remove("saltedPassword");

        return json;
    }

    public byte[] getPasswordSalt() {
        return passwordSalt;
    }

    public void setPasswordSalt(byte[] salt) {
        this.passwordSalt = salt;
    }

    public byte[] getSaltedPassword() {
        return saltedPassword;
    }

    public void setSaltedPassword(byte[] saltedPassword) {
        this.saltedPassword = saltedPassword;
    }
}
