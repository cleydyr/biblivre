package biblivre.update.v6_0_0$9_0_24$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class Update extends TranslationCreatorUpdate {

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(
                        "cataloging.error.attachment_not_found",
                        "pt-BR",
                        "Este registro não possui esse arquivo digital"),
                new TranslationModel(
                        "cataloging.error.attachment_not_found",
                        "en-US",
                        "This record does not have that digital file"),
                new TranslationModel(
                        "cataloging.error.attachment_not_found",
                        "es",
                        "Este registro no tiene ese archivo digital"));
    }
}
