package biblivre.update.v6_0_0$9_0_19$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class Update extends TranslationCreatorUpdate {

    static final String DEFAULT_PASSWORD = "login.error.default_password";
    static final String CHANGE_REQUIRED = "login.password.change_required";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        DEFAULT_PASSWORD, "pt-BR", "A nova senha não pode ser a senha padrão"),
                new TranslationModel(
                        DEFAULT_PASSWORD,
                        "es",
                        "La nueva contraseña no puede ser la contraseña estándar"),
                new TranslationModel(
                        DEFAULT_PASSWORD,
                        "en-US",
                        "The new password can't be the default password"),
                new TranslationModel(
                        CHANGE_REQUIRED,
                        "pt-BR",
                        "Você está usando a senha padrão. Escolha uma nova senha para continuar"),
                new TranslationModel(
                        CHANGE_REQUIRED,
                        "es",
                        "Usted está usando la contraseña estándar. Elija una nueva contraseña para"
                                + " continuar"),
                new TranslationModel(
                        CHANGE_REQUIRED,
                        "en-US",
                        "You are using the default password. Choose a new password to continue"));
    }
}
