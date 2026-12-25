package biblivre.core.translations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.core.utils.Constants;
import biblivre.reports.generated.api.model.RestLanguage;
import biblivre.reports.generated.api.model.RestLibraryTranslations;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class TranslationsApiDelegateImplTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void getTranslations_returnsTheLabelsOfTheLibraryInTheSessionLanguage() {
        TranslationsMap global = translationsMap(Constants.GLOBAL_SCHEMA, null);
        put(global, "menu.circulation", "Circulation");
        put(global, "menu.search", "Search");

        TranslationsMap library = translationsMap("library", global);
        put(library, "menu.circulation", "Front desk");
        // What the database answers for keys the library has not rewritten.
        put(library, "menu.search", "");
        put(library, "menu.untranslated", "");

        RestLibraryTranslations body = getTranslations(library);

        assertEquals("en-US", body.getLanguage());
        assertEquals(
                Map.of("menu.circulation", "Front desk", "menu.search", "Search"),
                body.getLabels());
        assertEquals(List.of("menu.circulation"), body.getCustomized());
    }

    @Test
    void getTranslations_listsTheLanguagesByName() {
        RestLibraryTranslations body =
                getTranslations(translationsMap(Constants.GLOBAL_SCHEMA, null));

        assertEquals(
                List.of(
                        new RestLanguage("en-US", "English (United States)"),
                        new RestLanguage("pt-BR", "Português (Brasil)")),
                body.getLanguages());
    }

    @Test
    void getTranslations_reportsNoCustomisedLabelInTheGlobalSchema() {
        TranslationsMap global = translationsMap(Constants.GLOBAL_SCHEMA, null);
        put(global, "menu.search", "Search");

        assertEquals(List.of(), getTranslations(global).getCustomized());
    }

    private static RestLibraryTranslations getTranslations(TranslationsMap translations) {
        LanguageBO languageBO = mock(LanguageBO.class);
        when(languageBO.getLanguages())
                .thenReturn(
                        Set.of(
                                language("pt-BR", "Português (Brasil)"),
                                language("en-US", "English (United States)")));

        TranslationBO translationBO = mock(TranslationBO.class);
        when(translationBO.get("en-US")).thenReturn(translations);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("language", "en-US");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        ResponseEntity<RestLibraryTranslations> response =
                new TranslationsApiDelegateImpl(languageBO, translationBO).getTranslations(null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());

        return response.getBody();
    }

    private static TranslationsMap translationsMap(String schema, TranslationsMap global) {
        return new TranslationsMap(schema, "en-US", 16, global);
    }

    private static void put(TranslationsMap translations, String key, String text) {
        TranslationDTO dto = new TranslationDTO();
        dto.setKey(key);
        dto.setText(text);
        translations.put(key, dto);
    }

    private static LanguageDTO language(String code, String name) {
        LanguageDTO dto = new LanguageDTO();
        dto.setLanguage(code);
        dto.setName(name);

        return dto;
    }
}
