package biblivre.login;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.utils.Constants;
import biblivre.core.utils.TextUtils;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * Takes the public password of the SQL templates away from administrators. Whoever knew it could
 * choose the permanent password of an administrator that nobody had claimed yet.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InitialAdminPassword {
    /** No characters that are easily mistaken for one another. */
    private static final String ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private static final int LENGTH = 20;

    /** Login 1 of every schema, in the SQL templates. */
    private static final int SHIPPED_ADMIN_ID = 1;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final LoginDAO loginDAO;
    private final InitialAdminPasswordProperties properties;

    /**
     * Gives each administrator of the current schema that still has the shipped password one that
     * only the operator can know, to be changed on the first login.
     *
     * @return the new password of the shipped administrator, if it was replaced
     */
    public Optional<String> replaceShippedPasswords() {
        String shippedAdminPassword = null;

        for (LoginDTO admin : loginDAO.listAdmins()) {
            if (!hasShippedPassword(admin)) {
                continue;
            }

            boolean shippedAdmin = admin.getId() == SHIPPED_ADMIN_ID;
            Optional<String> configured = shippedAdmin ? getConfiguredPassword() : Optional.empty();
            String password = configured.orElseGet(InitialAdminPassword::generate);
            byte[] salt = TextUtils.generatePasswordSalt();
            byte[] shippedHash = admin.getSaltedPassword();

            admin.setPasswordSalt(salt);
            admin.setSaltedPassword(TextUtils.encodeSaltedPassword(password, salt));

            // Logged before it is stored: stopping in between must not leave an account whose
            // password nobody has seen.
            log.warn(
                    "The login \"{}\" of \"{}\" had the public default password. Initial password,"
                            + " to be changed on the first login: {}",
                    admin.getLogin(),
                    SchemaThreadLocal.get(),
                    configured.isPresent()
                            ? "the value of BIBLIVRE_INITIAL_ADMIN_PASSWORD"
                            : password);

            if (!loginDAO.replacePassword(admin, shippedHash)) {
                log.warn("That login changed its password meanwhile. The one above is not valid.");
                continue;
            }

            if (shippedAdmin) {
                shippedAdminPassword = password;
            }
        }

        return Optional.ofNullable(shippedAdminPassword);
    }

    /**
     * Same as {@link #replaceShippedPasswords()} for the given schema, but a failure is only
     * logged: it must not keep the other libraries from starting, and the shipped password is
     * refused anyway.
     */
    public void tryReplaceShippedPasswords(String schema) {
        try {
            SchemaThreadLocal.withSchema(schema, () -> replaceShippedPasswords());
        } catch (RuntimeException e) {
            log.error("Can't replace the default passwords of \"{}\"", schema, e);
        }
    }

    private static boolean hasShippedPassword(LoginDTO login) {
        if (login.getPasswordSalt() == null || login.getSaltedPassword() == null) {
            return false;
        }

        String secret =
                login.isLegacyPassword()
                        ? TextUtils.encodePasswordSHA(LoginBO.DEFAULT_PASSWORD)
                        : LoginBO.DEFAULT_PASSWORD;

        return Arrays.equals(
                login.getSaltedPassword(),
                TextUtils.encodeSaltedPassword(secret, login.getPasswordSalt()));
    }

    private Optional<String> getConfiguredPassword() {
        String schema = SchemaThreadLocal.get();

        if (!Constants.GLOBAL_SCHEMA.equals(schema) && !Constants.SINGLE_SCHEMA.equals(schema)) {
            return Optional.empty();
        }

        return Optional.ofNullable(properties.initialAdminPassword())
                .filter(StringUtils::isNotBlank)
                .filter(password -> !LoginBO.isDefaultPassword(password));
    }

    private static String generate() {
        StringBuilder password = new StringBuilder(LENGTH);

        for (int i = 0; i < LENGTH; i++) {
            password.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }

        return password.toString();
    }
}
