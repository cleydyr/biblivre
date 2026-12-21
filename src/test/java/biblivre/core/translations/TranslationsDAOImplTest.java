package biblivre.core.translations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.utils.Constants;
import biblivre.update.translations.TranslationModel;
import biblivre.update.v6_0_0$9_0_16$alpha.Update;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class TranslationsDAOImplTest extends AbstractContainerDatabaseTest {

    private static final String RESAVE_KEY = "test.translations.global_resave";
    private static final String OVERRIDE_KEY = "test.translations.library_override";
    private static final int LOGGED_USER_ID = 1;

    @Autowired private TranslationBO translationBO;
    @Autowired private TranslationsDAOImpl translationsDAO;
    @Autowired private Update restoreLabelPrintTranslations;

    @Autowired private biblivre.update.v6_0_0$9_0_17$alpha.Update fixSpanishDatePattern;

    @AfterEach
    void tearDown() {
        remove(Constants.GLOBAL_SCHEMA, RESAVE_KEY);
        remove(Constants.SINGLE_SCHEMA, OVERRIDE_KEY);
        remove(Constants.GLOBAL_SCHEMA, OVERRIDE_KEY);
        SchemaThreadLocal.remove();
    }

    @Test
    void addSingleTranslation_keepsTheGlobalRowWhenTheTextIsUnchanged() {
        SchemaThreadLocal.withGlobalSchema(
                () -> {
                    translationBO.addSingleTranslation(
                            "pt-BR", RESAVE_KEY, "Texto", LOGGED_USER_ID);
                    translationBO.addSingleTranslation(
                            "pt-BR", RESAVE_KEY, "Texto", LOGGED_USER_ID);

                    assertEquals("Texto", translationBO.get("pt-BR").getText(RESAVE_KEY));
                });
    }

    @Test
    void addSingleTranslation_dropsALibraryOverrideThatRepeatsTheGlobalText() {
        SchemaThreadLocal.withGlobalSchema(
                () ->
                        translationBO.addSingleTranslation(
                                "pt-BR", OVERRIDE_KEY, "Global", LOGGED_USER_ID));

        SchemaThreadLocal.withSchema(
                "single",
                () -> {
                    translationBO.addSingleTranslation(
                            "pt-BR", OVERRIDE_KEY, "Local", LOGGED_USER_ID);
                    assertEquals("Local", translationBO.get("pt-BR").getText(OVERRIDE_KEY));

                    translationBO.addSingleTranslation(
                            "pt-BR", OVERRIDE_KEY, "Global", LOGGED_USER_ID);
                });

        SchemaThreadLocal.withGlobalSchema(
                () ->
                        translationBO.addSingleTranslation(
                                "pt-BR", OVERRIDE_KEY, "Global atualizado", LOGGED_USER_ID));

        SchemaThreadLocal.withSchema(
                "single",
                () ->
                        assertEquals(
                                "Global atualizado",
                                translationBO.get("pt-BR").getText(OVERRIDE_KEY)));
    }

    @Test
    void getCustomizedKeys_listsOnlyTheTextsTheLibraryHasRewritten() {
        SchemaThreadLocal.withGlobalSchema(
                () -> {
                    translationBO.addSingleTranslation(
                            "pt-BR", OVERRIDE_KEY, "Global", LOGGED_USER_ID);
                    translationBO.addSingleTranslation(
                            "pt-BR", RESAVE_KEY, "Global", LOGGED_USER_ID);
                });

        SchemaThreadLocal.withSchema(
                "single",
                () -> {
                    translationBO.addSingleTranslation(
                            "pt-BR", OVERRIDE_KEY, "Local", LOGGED_USER_ID);

                    Set<String> keys = translationBO.get("pt-BR").getCustomizedKeys();

                    assertTrue(keys.contains(OVERRIDE_KEY));
                    assertFalse(keys.contains(RESAVE_KEY));
                });
    }

    @Test
    void spanishDatePattern_readsTheYear() throws ParseException {
        fixSpanishDatePattern.doUpdate(null);

        String pattern =
                SchemaThreadLocal.withSchema(
                        "single", () -> translationBO.get("es").getText("format.date"));
        SimpleDateFormat format = new SimpleDateFormat(pattern);

        assertEquals("05/04/1990", format.format(format.parse("05/04/1990")));
    }

    @Test
    void restoreUpdate_reinsertsLabelPrintTranslationsDeletedFromGlobal() {
        try {
            for (TranslationModel translation :
                    restoreLabelPrintTranslations.getAdditionalTranslations()) {
                remove(Constants.GLOBAL_SCHEMA, translation.language(), translation.key());
            }

            SchemaThreadLocal.withGlobalSchema(
                    () -> {
                        for (TranslationModel translation :
                                restoreLabelPrintTranslations.getAdditionalTranslations()) {
                            assertEquals(
                                    "__" + translation.key() + "__",
                                    translationBO
                                            .get(translation.language())
                                            .getText(translation.key()));
                        }

                        restoreLabelPrintTranslations.doUpdate(null);
                        assertLabelPrintTranslations();

                        restoreLabelPrintTranslations.doUpdate(null);
                        assertLabelPrintTranslations();
                    });
        } finally {
            SchemaThreadLocal.withGlobalSchema(() -> restoreLabelPrintTranslations.doUpdate(null));
        }
    }

    private void assertLabelPrintTranslations() {
        for (TranslationModel translation :
                restoreLabelPrintTranslations.getAdditionalTranslations()) {
            assertEquals(
                    translation.text(),
                    translationBO.get(translation.language()).getText(translation.key()));
        }
    }

    private void remove(String schema, String key) {
        for (String language : new String[] {"pt-BR", "es", "en-US"}) {
            remove(schema, language, key);
        }
    }

    private void remove(String schema, String language, String key) {
        Map<String, String> keysToRemove = new HashMap<>();
        keysToRemove.put(key, "");
        SchemaThreadLocal.withSchema(
                schema, () -> translationBO.save(language, Map.of(), keysToRemove, LOGGED_USER_ID));
        clearTranslationCache();
    }

    private void clearTranslationCache() {
        mapField("translationsListCache").clear();
        mapField("translationsMapCache").clear();
    }

    @SuppressWarnings("unchecked")
    private Map<Object, Object> mapField(String fieldName) {
        return (Map<Object, Object>) ReflectionTestUtils.getField(translationsDAO, fieldName);
    }
}
