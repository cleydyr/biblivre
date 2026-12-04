package biblivre.update.v6_0_0$9_0_15$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** Message shown when a backup is started while another one is still running. */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String BACKUP_ALREADY_RUNNING =
            "administration.maintenance.backup.error.already_running";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        BACKUP_ALREADY_RUNNING,
                        "pt-BR",
                        "Já existe uma cópia de segurança em andamento. Aguarde ela terminar."),
                new TranslationModel(
                        BACKUP_ALREADY_RUNNING,
                        "en-US",
                        "A backup is already in progress. Wait for it to finish."),
                new TranslationModel(
                        BACKUP_ALREADY_RUNNING,
                        "es",
                        "Ya hay una copia de seguridad en curso. Espere a que termine."));
    }
}
