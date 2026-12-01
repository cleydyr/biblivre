package biblivre.update.v6_0_0$9_0_12$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** Message shown when creating a backup fails. */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String KEY = "administration.maintenance.backup.error.couldnt_create_backup";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return ADDITIONAL_TRANSLATIONS;
    }

    static final Collection<TranslationModel> ADDITIONAL_TRANSLATIONS =
            List.of(
                    new TranslationModel(
                            KEY,
                            "pt-BR",
                            "Não foi possível criar a cópia de segurança. Seus dados não foram"
                                    + " alterados. Tente de novo em alguns minutos. Se o erro"
                                    + " continuar, avise quem cuida do sistema."),
                    new TranslationModel(
                            KEY,
                            "en-US",
                            "The backup could not be created. Your data was not changed. Try again"
                                    + " in a few minutes. If the error continues, tell the person"
                                    + " who looks after the system."),
                    new TranslationModel(
                            KEY,
                            "es",
                            "No fue posible crear la copia de seguridad. Sus datos no cambiaron."
                                    + " Intente de nuevo en unos minutos. Si el error continúa,"
                                    + " avise a quien cuida el sistema."));
}
