package biblivre.core.configurations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.utils.Constants;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ConfigurationBOTest {

    @AfterEach
    void tearDown() {
        SchemaThreadLocal.remove();
    }

    @Test
    void getBoolean_rejectsUnsetSchemaInsteadOfReadingAnotherSchema() {
        SchemaThreadLocal.remove();
        ConfigurationsDAO configurationsDAO = mock(ConfigurationsDAO.class);
        when(configurationsDAO.list()).thenReturn(List.of());
        ConfigurationBO configurationBO = new ConfigurationBO();
        configurationBO.setConfigurationsDAO(configurationsDAO);

        IllegalStateException exception =
                assertThrows(
                        IllegalStateException.class,
                        () -> configurationBO.getBoolean(Constants.CONFIG_NEW_LIBRARY));

        assertTrue(exception.getMessage().contains("schema"));
        verify(configurationsDAO, never()).list();
    }

    @Test
    void validate_rejectsAnUnknownReportTimeZone() {
        SchemaThreadLocal.setSchema("single");
        ConfigurationBO configurationBO = configurationBO(List.of());
        ConfigurationsDTO submitted =
                new ConfigurationsDTO(Constants.CONFIG_TIMEZONE, "Mars/Olympus");

        ValidationException exception =
                assertThrows(
                        ValidationException.class,
                        () -> configurationBO.validate(List.of(submitted), false, 1));

        assertTrue(
                exception.getErrorList().stream()
                        .anyMatch(
                                error ->
                                        Constants.CONFIG_TIMEZONE.equals(error.getLeft())
                                                && "administration.configurations.error.invalid_timezone"
                                                        .equals(error.getRight())));
    }

    @Test
    void validate_acceptsAmericaSaoPaulo() throws ValidationException {
        SchemaThreadLocal.setSchema("single");
        ConfigurationBO configurationBO =
                configurationBO(List.of(new ConfigurationsDTO(Constants.CONFIG_TIMEZONE, "UTC")));
        ConfigurationsDTO submitted =
                new ConfigurationsDTO(Constants.CONFIG_TIMEZONE, "America/Sao_Paulo");

        List<ConfigurationsDTO> valid = configurationBO.validate(List.of(submitted), false, 1);

        assertEquals(1, valid.size());
        assertEquals("America/Sao_Paulo", valid.get(0).getValue());
    }

    private static ConfigurationBO configurationBO(List<ConfigurationsDTO> stored) {
        ConfigurationsDAO configurationsDAO = mock(ConfigurationsDAO.class);
        when(configurationsDAO.list()).thenReturn(stored);
        ConfigurationBO configurationBO = new ConfigurationBO();
        configurationBO.setConfigurationsDAO(configurationsDAO);
        return configurationBO;
    }
}
