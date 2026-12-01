package biblivre.update;

import static org.junit.jupiter.api.Assertions.assertEquals;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import org.junit.jupiter.api.Test;

class BackupCreationFailureMessageTest {

    private static final String KEY =
            "administration.maintenance.backup.error.couldnt_create_backup";

    private static final String PORTUGUESE =
            "Não foi possível criar a cópia de segurança. Seus dados não foram alterados. Tente de"
                    + " novo em alguns minutos. Se o erro continuar, avise quem cuida do sistema.";

    @Test
    void portugueseTextTellsTheReaderTheDataIsUnchangedAndWhatToDoNext() {
        assertEquals(PORTUGUESE, portugueseText(new biblivre.update.v6_0_0$9_0_12$alpha.Update()));
        assertEquals(PORTUGUESE, portugueseText(new biblivre.update.v6_0_0$9_0_13$alpha.Update()));
    }

    private static String portugueseText(TranslationCreatorUpdate update) {
        return update.getAdditionalTranslations().stream()
                .filter(translation -> KEY.equals(translation.key()))
                .filter(translation -> "pt-BR".equals(translation.language()))
                .map(TranslationModel::text)
                .findFirst()
                .orElseThrow();
    }
}
