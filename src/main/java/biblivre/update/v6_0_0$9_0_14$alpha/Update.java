package biblivre.update.v6_0_0$9_0_14$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** Message shown when the external ISBN provider is unavailable (HTTP 503). */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String ISBN_LOOKUP_UNAVAILABLE =
            "cataloging.bibliographic.isbn_lookup.unavailable";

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
                                + " registro manualmente."));
    }
}
