package biblivre.update.v6_0_0$9_0_22$alpha;

import biblivre.update.exception.UpdateException;
import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** Marks the logins whose password was given to them and has to be changed on the first login. */
@Component
public class Update extends TranslationCreatorUpdate {

    @Override
    public void doUpdate(Connection connection) {
        addPasswordChangeRequiredColumn(connection);

        super.doUpdate(connection);
    }

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
        addPasswordChangeRequiredColumn(connection);
    }

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        "administration.setup.clean_install.description",
                        "es",
                        "En caso que usted no tenga o no desee restaurar un backup, esta opción permitirá iniciar el uso del BIBLIVRE con una base de datos vacía. Luego de entrar en el BIBLIVRE por primera vez, utilice el login <strong>admin</strong> y la contraseña inicial mostrada al final para entrar al sistema y configurar su nueva biblioteca."),
                new TranslationModel(
                        "administration.setup.clean_install.description",
                        "pt-BR",
                        "Caso você não tenha ou não queira restaurar um backup, esta opção permitirá iniciar o uso do BIBLIVRE com uma base de dados vazia. Após entrar no BIBLIVRE pela primeira vez, utilize o login <strong>admin</strong> e a senha inicial mostrada ao final para acessar o sistema e configurar sua nova biblioteca."),
                new TranslationModel(
                        "administration.setup.clean_install.description",
                        "en-US",
                        "If you do not have or do not wish to restore a backup, this option will allow start using BIBLIVRE with an empty database. When entering BIBLIVRE for the first time, use the login <strong>admin</strong> and the initial password shown at the end to access the system and configure your new library."),
                new TranslationModel(
                        "login.password.change_required",
                        "pt-BR",
                        "Você está usando a senha inicial. Escolha uma nova senha para continuar"),
                new TranslationModel(
                        "login.password.change_required",
                        "es",
                        "Usted está usando la contraseña inicial. Elija una nueva contraseña para continuar"),
                new TranslationModel(
                        "login.password.change_required",
                        "en-US",
                        "You are using the initial password. Choose a new password to continue"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.title",
                        "pt-BR",
                        "Senha inicial do administrador"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.description",
                        "pt-BR",
                        "Anote a senha inicial do login <strong>admin</strong> desta biblioteca. Ela não será mostrada de novo e deve ser trocada no primeiro acesso:"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.title",
                        "es",
                        "Contraseña inicial del administrador"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.description",
                        "es",
                        "Anote la contraseña inicial del login <strong>admin</strong> de esta biblioteca. No se mostrará de nuevo y debe cambiarse en el primer acceso:"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.title",
                        "en-US",
                        "Initial administrator password"),
                new TranslationModel(
                        "multi_schema.manage.initial_password.description",
                        "en-US",
                        "Write down the initial password of the <strong>admin</strong> login of this library. It will not be shown again and must be changed on the first login:"));
    }

    private static void addPasswordChangeRequiredColumn(Connection connection) {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "ALTER TABLE logins ADD COLUMN IF NOT EXISTS password_change_required boolean"
                            + " NOT NULL DEFAULT false");
        } catch (SQLException sqlException) {
            throw new UpdateException(
                    "can't add password_change_required column to logins table", sqlException);
        }
    }
}
