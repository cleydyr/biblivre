package biblivre.update.v6_0_0$9_0_23$alpha;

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
                        "administration.configurations.error.managed_by_server",
                        "pt-BR",
                        "Esta configuração é controlada pelo administrador do servidor."),
                new TranslationModel(
                        "administration.configurations.error.managed_by_server",
                        "en-US",
                        "This configuration is controlled by the server administrator."),
                new TranslationModel(
                        "administration.configurations.error.managed_by_server",
                        "es",
                        "Esta configuración es controlada por el administrador del servidor."),
                new TranslationModel(
                        "administration.configurations.error.too_many_results_per_page",
                        "pt-BR",
                        "O máximo é de 100 resultados por página."),
                new TranslationModel(
                        "administration.configurations.error.too_many_results_per_page",
                        "en-US",
                        "The maximum is 100 results per page."),
                new TranslationModel(
                        "administration.configurations.error.too_many_results_per_page",
                        "es",
                        "El máximo es de 100 resultados por página."));
    }
}
