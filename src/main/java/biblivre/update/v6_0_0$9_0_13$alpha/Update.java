package biblivre.update.v6_0_0$9_0_13$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Portuguese backup-failure message for databases that already applied {@code v6_0_0$9_0_12$alpha}
 * while that update still stored the short sentence.
 */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String KEY = "administration.maintenance.backup.error.couldnt_create_backup";

    static final String PORTUGUESE =
            "Não foi possível criar a cópia de segurança. Seus dados não foram alterados. Tente de"
                    + " novo em alguns minutos. Se o erro continuar, avise quem cuida do sistema.";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(new TranslationModel(KEY, "pt-BR", PORTUGUESE));
    }
}
