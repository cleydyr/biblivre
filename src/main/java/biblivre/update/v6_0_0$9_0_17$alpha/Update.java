package biblivre.update.v6_0_0$9_0_17$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Fixes the Spanish date pattern. It was {@code dd/MM/aaaa}, where {@code aaaa} is an AM/PM marker
 * instead of a year, so the server rejected every date typed in a user form in Spanish.
 */
@Component
public class Update extends TranslationCreatorUpdate {

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(new TranslationModel("format.date", "es", "dd/MM/yyyy"));
    }
}
