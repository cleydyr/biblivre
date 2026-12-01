package biblivre.update.v6_0_0$9_0_13$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Backup-failure message for databases that already applied {@code v6_0_0$9_0_12$alpha} while that
 * update still stored the short sentence.
 */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String KEY = "administration.maintenance.backup.error.couldnt_create_backup";

    static final String PORTUGUESE =
            "Não foi possível criar a cópia de segurança. Seus dados não foram alterados. Tente de"
                    + " novo em alguns minutos. Se o erro continuar, avise quem cuida do sistema.";

    static final String ENGLISH =
            "The backup could not be created. Your data was not changed. Try again in a few"
                    + " minutes. If the error continues, tell the person who looks after the"
                    + " system.";

    static final String SPANISH =
            "No fue posible crear la copia de seguridad. Sus datos no cambiaron. Intente de nuevo"
                    + " en unos minutos. Si el error continúa, avise a quien cuida el sistema.";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(KEY, "pt-BR", PORTUGUESE),
                new TranslationModel(KEY, "en-US", ENGLISH),
                new TranslationModel(KEY, "es", SPANISH));
    }
}
