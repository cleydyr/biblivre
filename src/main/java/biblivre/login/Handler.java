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

import biblivre.administration.backup.BackupBO;
import biblivre.administration.backup.BackupDTO;
import biblivre.administration.indexing.IndexingBO;
import biblivre.administration.permissions.PermissionBO;
import biblivre.core.AbstractHandler;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPointTypes;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.enums.ActionResult;
import biblivre.core.utils.CalendarUtils;
import biblivre.core.utils.TextUtils;
import biblivre.login.audit.SuccessfulLoginNotifier;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Collection;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

@Component
public class Handler extends AbstractHandler {
    private static final String PASSWORD_CHANGE_REQUIRED = "password_change_required";

    private LoginBO loginBO;
    private IndexingBO indexingBO;
    private PermissionBO permissionBO;
    private BackupBO backupBO;
    private SuccessfulLoginNotifier successfulLoginNotifier;

    @Autowired MenuProvider menuProvider;

    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    public void login(ExtendedRequest request, ExtendedResponse response) {

        String username = request.getString("username");
        String password = request.getString("password");

        if (StringUtils.isBlank(username) || StringUtils.isBlank(password)) {
            setMessage(ActionResult.WARNING, "login.access_denied");
            setJspURL("/WEB-INF/jsp/index.jsp");
            return;
        }

        LoginDTO user = loginBO.login(username, password);

        if (user != null) {
            boolean passwordChangeRequired =
                    user.isPasswordChangeRequired() || LoginBO.isDefaultPassword(password);

            _openSession(request, response, user, passwordChangeRequired);

            successfulLoginNotifier.notifySuccessfulLogin(user, request);

            put(PASSWORD_CHANGE_REQUIRED, passwordChangeRequired);

            if (passwordChangeRequired) {
                setMessage(ActionResult.NORMAL, "login.password.change_required");
                setJspURL("/WEB-INF/jsp/administration/password.jsp");
                return;
            }

            setMessage(ActionResult.NORMAL, "login.welcome");
        } else {
            setMessage(ActionResult.WARNING, "login.access_denied");
        }

        setJspURL("/WEB-INF/jsp/index.jsp");
    }

    public void session(ExtendedRequest request, ExtendedResponse response) {
        JSONObject json = getJson();
        Optional<LoginDTO> user = request.getLoggedUser().filter(login -> login.getId() > 0);
        json.put("logged", user.isPresent());
        user.ifPresent(
                login -> {
                    json.put("username", login.getLogin());
                    json.put(
                            PASSWORD_CHANGE_REQUIRED,
                            request.getAuthorizationPoints().isPasswordChangeRequired());
                });
        setMessage(ActionResult.NORMAL);
    }

    private void authenticateWithSpringSecurity(
            LoginDTO user, HttpServletRequest request, HttpServletResponse response) {
        Collection<? extends GrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_USER"));

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user.getLogin(), null, authorities);

        SecurityContextHolderStrategy securityContextHolderStrategy =
                SecurityContextHolder.getContextHolderStrategy();

        SecurityContext context = securityContextHolderStrategy.createEmptyContext();

        context.setAuthentication(authentication);

        securityContextHolderStrategy.setContext(context);

        securityContextRepository.saveContext(context, request, response);
    }

    public void logout(ExtendedRequest request, ExtendedResponse response) {

        String language = request.getLanguage();
        HttpSession session = request.getSession();

        Enumeration<String> attributes = session.getAttributeNames();

        while (attributes.hasMoreElements()) {
            String attribute = attributes.nextElement();

            if (attribute != null && attribute.startsWith(SchemaThreadLocal.get() + ".")) {
                session.removeAttribute(attribute);
            }
        }

        request.setScopedSessionAttribute("language", language);

        setMessage(ActionResult.NORMAL, "login.goodbye");
        setJspURL("/WEB-INF/jsp/index.jsp");
    }

    public void changePassword(ExtendedRequest request, ExtendedResponse response) {

        int loggedId = request.getLoggedUserId();

        String newPassword = request.getString("new_password");

        LoginDTO login = loginBO.get(loggedId);

        login.setModifiedBy(loggedId);

        byte[] passwordSalt = TextUtils.generatePasswordSalt();

        login.setSaltedPassword(TextUtils.encodeSaltedPassword(newPassword, passwordSalt));

        login.setPasswordSalt(passwordSalt);

        if (!loginBO.update(login)) {
            setMessage(ActionResult.WARNING, "error.runtime_error");
            setJspURL("/WEB-INF/jsp/administration/password.jsp");
            return;
        }

        _openSession(request, response, login, false);

        setMessage(ActionResult.SUCCESS, "login.password.success");
        setJspURL("/WEB-INF/jsp/administration/password.jsp");
    }

    private void _openSession(
            ExtendedRequest request,
            ExtendedResponse response,
            LoginDTO user,
            boolean passwordChangeRequired) {
        AuthorizationPoints atps = permissionBO.getUserAuthorizationPoints(user);

        atps.setPasswordChangeRequired(passwordChangeRequired);

        request.setScopedSessionAttribute("system_warning_password", passwordChangeRequired);

        if (!SchemaThreadLocal.isGlobalSchema()) {
            _checkLastBackup(request, atps);

            _checkOutdatedIndexes(request, atps);
        }

        _populateSessionAttributes(request, user, atps);

        // Some REST endpoints only ask Spring Security for an authenticated session, so it must
        // not have one before the password is changed, not even from an earlier login.
        if (passwordChangeRequired) {
            SecurityContextHolder.clearContext();
            securityContextRepository.saveContext(
                    SecurityContextHolder.createEmptyContext(), request, response);
        } else {
            authenticateWithSpringSecurity(user, request, response);
        }
    }

    private void _populateSessionAttributes(
            ExtendedRequest request, LoginDTO user, AuthorizationPoints atps) {

        request.setScopedSessionAttribute(LoggedUser.SESSION_ATTRIBUTE, user);
        request.setScopedSessionAttribute("logged_user_atps", atps);

        try {
            _populateMenus(request, atps);
        } catch (Exception e) { // Should never happen
            this.setMessage(e);
        }
    }

    private void _checkLastBackup(ExtendedRequest request, AuthorizationPoints atps) {

        if (atps.isAllowed(AuthorizationPointTypes.ADMINISTRATION_BACKUP)) {
            boolean warningBackup;

            BackupDTO lastBackup = backupBO.getLastBackup();

            if (lastBackup == null) {
                // bbo.simpleBackup();
                warningBackup = true;
            } else {
                int diff =
                        CalendarUtils.calculateDateDifference(lastBackup.getCreated(), new Date());

                warningBackup = (diff >= 3);
            }

            request.setScopedSessionAttribute("system_warning_backup", warningBackup);
        }
    }

    private void _checkOutdatedIndexes(ExtendedRequest request, AuthorizationPoints atps) {
        if (atps.isAllowed(AuthorizationPointTypes.ADMINISTRATION_INDEXING)) {
            boolean warningReindex = indexingBO.isIndexOutdated();
            request.setScopedSessionAttribute("system_warning_reindex", warningReindex);
        }
    }

    private void _populateMenus(ExtendedRequest request, AuthorizationPoints atps) {

        request.setSessionAttribute(
                "modules", menuProvider.getAllowedModules(item -> atps.isAllowed("menu", item)));
    }

    @Autowired
    public void setLoginBO(LoginBO loginBO) {
        this.loginBO = loginBO;
    }

    @Autowired
    public void setIndexingBO(IndexingBO indexingBO) {
        this.indexingBO = indexingBO;
    }

    @Autowired
    public void setPermissionBO(PermissionBO permissionBO) {
        this.permissionBO = permissionBO;
    }

    @Autowired
    public void setBackupBO(BackupBO backupBO) {
        this.backupBO = backupBO;
    }

    @Autowired
    public void setSuccessfulLoginNotifier(SuccessfulLoginNotifier successfulLoginNotifier) {
        this.successfulLoginNotifier = successfulLoginNotifier;
    }
}
