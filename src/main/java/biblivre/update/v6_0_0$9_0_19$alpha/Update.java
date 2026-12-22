package biblivre.update.v6_0_0$9_0_19$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class Update extends TranslationCreatorUpdate {

    static final String REFUSED_DEFAULT_KEY = "login.error.default_password";
    static final String CHANGE_REQUIRED_KEY = "login.password.change_required";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        REFUSED_DEFAULT_KEY, "pt-BR", "A nova senha não pode ser a senha padrão"),
                new TranslationModel(
                        REFUSED_DEFAULT_KEY,
                        "es",
                        "La nueva contraseña no puede ser la contraseña estándar"),
                new TranslationModel(
                        REFUSED_DEFAULT_KEY,
                        "en-US",
                        "The new password can't be the default password"),
                new TranslationModel(
                        CHANGE_REQUIRED_KEY,
                        "pt-BR",
                        "Você está usando a senha padrão. Escolha uma nova senha para continuar"),
                new TranslationModel(
                        CHANGE_REQUIRED_KEY,
                        "es",
                        "Usted está usando la contraseña estándar. Elija una nueva contraseña para"
                                + " continuar"),
                new TranslationModel(
                        CHANGE_REQUIRED_KEY,
                        "en-US",
                        "You are using the default password. Choose a new password to continue"));
    }
}
