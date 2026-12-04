package biblivre.update.v6_0_0$9_0_14$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Messages for an unavailable ISBN provider (HTTP 503) and for a backup started while another is
 * still running.
 */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String ISBN_LOOKUP_UNAVAILABLE =
            "cataloging.bibliographic.isbn_lookup.unavailable";

    static final String BACKUP_ALREADY_RUNNING =
            "administration.maintenance.backup.error.already_running";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        ISBN_LOOKUP_UNAVAILABLE,
                        "pt-BR",
                        "A consulta por ISBN está temporariamente indisponível. Preencha o"
                                + " registro manualmente."),
                new TranslationModel(
                        ISBN_LOOKUP_UNAVAILABLE,
                        "en-US",
                        "ISBN lookup is temporarily unavailable. Please fill in the record"
                                + " manually."),
                new TranslationModel(
                        ISBN_LOOKUP_UNAVAILABLE,
                        "es",
                        "La búsqueda por ISBN no está disponible temporalmente. Complete el"
                                + " registro manualmente."),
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
