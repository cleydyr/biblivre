package biblivre.update.v6_0_0$9_0_17$alpha;

import biblivre.core.enums.ReportTimeZone;
import biblivre.core.translations.TranslationBO;
import biblivre.core.utils.Constants;
import biblivre.update.UpdateService;
import biblivre.update.exception.UpdateException;
import biblivre.update.translations.TranslationModel;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Adds {@code general.timezone} so report clocks can be printed in a chosen IANA zone. The default
 * is {@code America/Sao_Paulo}. Translations live in the global schema; the configuration row is
 * inserted in each library schema.
 */
@Component
public class Update implements UpdateService {

    static final String INVALID_TIMEZONE = "administration.configurations.error.invalid_timezone";
    static final String TITLE = "administration.configuration.title." + Constants.CONFIG_TIMEZONE;
    static final String DESCRIPTION =
            "administration.configuration.description." + Constants.CONFIG_TIMEZONE;

    @Override
    public void doUpdate(Connection connection) {
        for (TranslationModel entry : translations()) {
            translationBO.addSingleTranslation(entry.language(), entry.key(), entry.text());
        }
    }

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
        insertTimezoneConfiguration(connection);
    }

    static void insertTimezoneConfiguration(Connection connection) {
        try (PreparedStatement statement =
                connection.prepareStatement(
                        """
                        INSERT INTO configurations ("key", value, "type", required)
                        VALUES (?, ?, 'string', true)
                        ON CONFLICT DO NOTHING
                        """)) {
            statement.setString(1, Constants.CONFIG_TIMEZONE);
            statement.setString(2, ReportTimeZone.DEFAULT.getZoneId());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new UpdateException("can't add report timezone configuration", exception);
        }
    }

    static Collection<TranslationModel> translations() {
        return List.of(
                new TranslationModel(TITLE, "pt-BR", "Fuso horário dos relatórios"),
                new TranslationModel(TITLE, "es", "Zona horaria de los informes"),
                new TranslationModel(TITLE, "en-US", "Report time zone"),
                new TranslationModel(
                        DESCRIPTION,
                        "pt-BR",
                        "Fuso horário usado na data e hora impressas quando um relatório é"
                                + " gerado. O padrão é o horário de Brasília (America/Sao_Paulo)."),
                new TranslationModel(
                        DESCRIPTION,
                        "es",
                        "Zona horaria usada en la fecha y hora impresas al generar un informe. El"
                                + " valor predeterminado es el horario de Brasilia"
                                + " (America/Sao_Paulo)."),
                new TranslationModel(
                        DESCRIPTION,
                        "en-US",
                        "Time zone used for the date and time printed when a report is generated."
                                + " The default is Brasília time (America/Sao_Paulo)."),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_SAO_PAULO",
                        "pt-BR",
                        "Brasil (Brasília) - America/Sao_Paulo"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_SAO_PAULO",
                        "es",
                        "Brasil (Brasilia) - America/Sao_Paulo"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_SAO_PAULO",
                        "en-US",
                        "Brazil (Brasília) - America/Sao_Paulo"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_MANAUS",
                        "pt-BR",
                        "Brasil (Manaus) - America/Manaus"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_MANAUS",
                        "es",
                        "Brasil (Manaus) - America/Manaus"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_MANAUS",
                        "en-US",
                        "Brazil (Manaus) - America/Manaus"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_RIO_BRANCO",
                        "pt-BR",
                        "Brasil (Rio Branco) - America/Rio_Branco"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_RIO_BRANCO",
                        "es",
                        "Brasil (Rio Branco) - America/Rio_Branco"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_RIO_BRANCO",
                        "en-US",
                        "Brazil (Rio Branco) - America/Rio_Branco"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_NORONHA",
                        "pt-BR",
                        "Brasil (Fernando de Noronha) - America/Noronha"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_NORONHA",
                        "es",
                        "Brasil (Fernando de Noronha) - America/Noronha"),
                new TranslationModel(
                        "administration.configuration.timezone.AMERICA_NORONHA",
                        "en-US",
                        "Brazil (Fernando de Noronha) - America/Noronha"),
                new TranslationModel("administration.configuration.timezone.UTC", "pt-BR", "UTC"),
                new TranslationModel("administration.configuration.timezone.UTC", "es", "UTC"),
                new TranslationModel("administration.configuration.timezone.UTC", "en-US", "UTC"),
                new TranslationModel(
                        INVALID_TIMEZONE,
                        "pt-BR",
                        "Fuso horário inválido. Use um identificador IANA, como"
                                + " America/Sao_Paulo."),
                new TranslationModel(
                        INVALID_TIMEZONE,
                        "es",
                        "Zona horaria inválida. Use un identificador IANA, como"
                                + " America/Sao_Paulo."),
                new TranslationModel(
                        INVALID_TIMEZONE,
                        "en-US",
                        "Invalid time zone. Use an IANA id such as America/Sao_Paulo."));
    }

    private TranslationBO translationBO;

    @Autowired
    public void setTranslationsBO(TranslationBO translationBO) {
        this.translationBO = translationBO;
    }
}
