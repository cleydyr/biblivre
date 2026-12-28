package biblivre.update.v6_0_0$9_0_24$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** Message shown when a library uploads a backup that holds several libraries. */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String MULTIPLE_LIBRARIES_IN_UPLOAD =
            "administration.maintenance.backup.error.multiple_libraries_in_upload";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        MULTIPLE_LIBRARIES_IN_UPLOAD,
                        "pt-BR",
                        "Este backup contém várias bibliotecas. Peça à administração geral que"
                                + " restaure a sua."),
                new TranslationModel(
                        MULTIPLE_LIBRARIES_IN_UPLOAD,
                        "en-US",
                        "This backup holds several libraries. Ask the global administration to"
                                + " restore yours."),
                new TranslationModel(
                        MULTIPLE_LIBRARIES_IN_UPLOAD,
                        "es",
                        "Este backup contiene varias bibliotecas. Pida a la administración general"
                                + " que restaure la suya."));
    }
}
