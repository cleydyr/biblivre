package biblivre.core.translations;

import biblivre.reports.generated.api.TranslationsApiDelegate;
import biblivre.reports.generated.api.model.RestLanguage;
import biblivre.reports.generated.api.model.RestLibraryTranslations;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

@Service
public class TranslationsApiDelegateImpl implements TranslationsApiDelegate {
    private final LanguageBO languageBO;
    private final TranslationBO translationBO;

    public TranslationsApiDelegateImpl(LanguageBO languageBO, TranslationBO translationBO) {
        this.languageBO = languageBO;
        this.translationBO = translationBO;
    }

    /**
     * {@code i18n} is not read here: {@link biblivre.core.ExtendedRequest} takes it from every
     * request, checks it, and keeps the choice in the session the classic interface also uses.
     */
    @Override
    public ResponseEntity<RestLibraryTranslations> getTranslations(String i18n) {
        String language =
                (String)
                        RequestContextHolder.currentRequestAttributes()
                                .getAttribute("language", RequestAttributes.SCOPE_REQUEST);
        TranslationsMap translations = translationBO.get(language);

        RestLibraryTranslations body = new RestLibraryTranslations();
        body.setLanguage(language);
        body.setLanguages(getLanguages());
        body.setLabels(getLabels(translations));
        body.setCustomized(translations.getCustomizedKeys().stream().sorted().toList());

        return new ResponseEntity<>(body, HttpStatus.OK);
    }

    private List<RestLanguage> getLanguages() {
        return languageBO.getLanguages().stream()
                .sorted(Comparator.comparing(LanguageDTO::getName))
                .map(dto -> new RestLanguage(dto.getLanguage(), dto.getName()))
                .toList();
    }

    /** Untranslated keys are left out, so that clients can fall back to their own text. */
    private static Map<String, String> getLabels(TranslationsMap translations) {
        return translations.getAll().entrySet().stream()
                .filter(entry -> StringUtils.isNotEmpty(entry.getValue().getText()))
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().getText()));
    }
}
