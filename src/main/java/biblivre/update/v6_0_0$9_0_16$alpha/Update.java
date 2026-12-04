package biblivre.update.v6_0_0$9_0_16$alpha;

import biblivre.update.translations.TranslationCreatorUpdate;
import biblivre.update.translations.TranslationModel;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Restores label-print alignment translations.
 *
 * <p>{@code v6_0_0$1_0_1$alpha} inserted them into {@code global.translations}. {@code
 * v6_0_0$7_0_1$alpha} saved the same texts again, and the Java port of {@code
 * global.update_translation} deleted a global row whenever the new text matched the stored one.
 * Databases that already applied {@code 7_0_1} are missing these keys.
 */
@Component
public class Update extends TranslationCreatorUpdate {

    static final String TITLE =
            "administration.configuration.title.holding.label_print_paragraph_alignment";
    static final String DESCRIPTION =
            "administration.configuration.description.holding.label_print_paragraph_alignment";
    static final String ALIGN_CENTER = "administration.configuration.label_print.ALIGN_CENTER";
    static final String ALIGN_JUSTIFIED_ALL =
            "administration.configuration.label_print.ALIGN_JUSTIFIED_ALL";
    static final String ALIGN_JUSTIFIED =
            "administration.configuration.label_print.ALIGN_JUSTIFIED";
    static final String ALIGN_LEFT = "administration.configuration.label_print.ALIGN_LEFT";
    static final String ALIGN_RIGHT = "administration.configuration.label_print.ALIGN_RIGHT";

    @Override
    public Collection<TranslationModel> getAdditionalTranslations() {
        return List.of(
                new TranslationModel(TITLE, "pt-BR", "Alinhamento de parágrafo"),
                new TranslationModel(TITLE, "es", "Alineación de párrafo"),
                new TranslationModel(TITLE, "en-US", "Paragraph alignment"),
                new TranslationModel(
                        DESCRIPTION,
                        "pt-BR",
                        "Alinhamento de parágrafo que será utilizado em cada etiqueta impressa"),
                new TranslationModel(
                        DESCRIPTION,
                        "es",
                        "Alineación de párrafo que va a ser usado en cada etiqueta impresa"),
                new TranslationModel(
                        DESCRIPTION,
                        "en-US",
                        "Paragraph alignment which will be used in each printed label"),
                new TranslationModel(ALIGN_CENTER, "pt-BR", "Centralizado"),
                new TranslationModel(ALIGN_CENTER, "es", "Centrado"),
                new TranslationModel(ALIGN_CENTER, "en-US", "Center"),
                new TranslationModel(ALIGN_JUSTIFIED_ALL, "pt-BR", "Justificado (tudo)"),
                new TranslationModel(ALIGN_JUSTIFIED_ALL, "es", "Justificado (todo)"),
                new TranslationModel(ALIGN_JUSTIFIED_ALL, "en-US", "Justified (all)"),
                new TranslationModel(ALIGN_JUSTIFIED, "pt-BR", "Justificado"),
                new TranslationModel(ALIGN_JUSTIFIED, "es", "Justificado"),
                new TranslationModel(ALIGN_JUSTIFIED, "en-US", "Justified"),
                new TranslationModel(ALIGN_LEFT, "pt-BR", "À esquerda"),
                new TranslationModel(ALIGN_LEFT, "es", "A la izquierda"),
                new TranslationModel(ALIGN_LEFT, "en-US", "Left"),
                new TranslationModel(ALIGN_RIGHT, "pt-BR", "À direita"),
                new TranslationModel(ALIGN_RIGHT, "es", "A la derecha"),
                new TranslationModel(ALIGN_RIGHT, "en-US", "Right"));
    }
}
