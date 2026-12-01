package biblivre.update;

import static org.junit.jupiter.api.Assertions.assertEquals;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class BackupCreationFailureMessageTest {

    private static final String KEY =
            "administration.maintenance.backup.error.couldnt_create_backup";

    private static final Map<String, String> TEXTS =
            Map.of(
                    "pt-BR",
                    "Não foi possível criar a cópia de segurança. Seus dados não foram alterados."
                            + " Tente de novo em alguns minutos. Se o erro continuar, avise quem"
                            + " cuida do sistema.",
                    "en-US",
                    "The backup could not be created. Your data was not changed. Try again in a few"
                            + " minutes. If the error continues, tell the person who looks after"
                            + " the system.",
                    "es",
                    "No fue posible crear la copia de seguridad. Sus datos no cambiaron. Intente de"
                            + " nuevo en unos minutos. Si el error continúa, avise a quien cuida el"
                            + " sistema.");

    @Test
    void everyLanguageSaysTheDataIsUnchangedAndWhatToDoNext() {
        assertEquals(TEXTS, texts(new biblivre.update.v6_0_0$9_0_12$alpha.Update()));
        assertEquals(TEXTS, texts(new biblivre.update.v6_0_0$9_0_13$alpha.Update()));
    }

    private static Map<String, String> texts(TranslationCreatorUpdate update) {
        return update.getAdditionalTranslations().stream()
                .filter(translation -> KEY.equals(translation.key()))
                .collect(Collectors.toMap(TranslationModel::language, TranslationModel::text));
    }
}
