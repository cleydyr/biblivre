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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    void validate_acceptsServerConfigurationsFromALibraryByDefault() {
        ConfigurationBO configurationBO = configurationBO(false);
        SchemaThreadLocal.setSchema("library");

        assertEquals(
                1, validate(configurationBO, Constants.CONFIG_SEARCH_RESULT_LIMIT, "7").size());
        assertEquals(1, validate(configurationBO, Constants.CONFIG_BACKUP_PATH, "/tmp").size());
        assertEquals(
                1,
                validate(configurationBO, Constants.CONFIG_SEARCH_RESULTS_PER_PAGE, "500").size());
        assertEquals("50", configurationBO.getString(Constants.CONFIG_SEARCH_RESULT_LIMIT));
    }

    @ParameterizedTest
    @CsvSource({
        "general.backup_path, /tmp",
        "search.result_limit, 999999",
        "general.multi_schema, false",
        "search.results_per_page, 101",
        "search.results_per_page, 99999999999999999999"
    })
    void validate_rejectsServerConfigurationsFromAManagedLibrary(String key, String value) {
        ConfigurationBO configurationBO = configurationBO(true);
        SchemaThreadLocal.setSchema("library");

        ValidationException exception =
                assertThrows(
                        ValidationException.class, () -> validate(configurationBO, key, value));

        assertEquals(key, exception.getErrorList().getFirst().getLeft());
    }

    @Test
    void validate_ignoresUnchangedServerConfigurationsFromAManagedLibrary() {
        ConfigurationBO configurationBO = configurationBO(true);
        SchemaThreadLocal.setSchema("library");

        assertTrue(
                validate(configurationBO, Constants.CONFIG_SEARCH_RESULT_LIMIT, "6000").isEmpty());
    }

    @Test
    void validate_acceptsLibraryConfigurationsFromAManagedLibrary() {
        ConfigurationBO configurationBO = configurationBO(true);
        SchemaThreadLocal.setSchema("library");

        assertEquals(
                1,
                validate(configurationBO, Constants.CONFIG_SEARCH_RESULTS_PER_PAGE, "100").size());
        assertEquals(1, validate(configurationBO, Constants.CONFIG_TITLE, "Library").size());
    }

    @Test
    void validate_acceptsServerConfigurationsFromTheManagedGlobalAdministration() {
        ConfigurationBO configurationBO = configurationBO(true);
        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);

        assertEquals(
                1, validate(configurationBO, Constants.CONFIG_SEARCH_RESULT_LIMIT, "7").size());
    }

    @Test
    void getString_readsServerConfigurationsOfAManagedLibraryFromGlobal() {
        ConfigurationBO configurationBO = configurationBO(true);
        SchemaThreadLocal.setSchema("library");

        assertEquals("6000", configurationBO.getString(Constants.CONFIG_SEARCH_RESULT_LIMIT));
        assertEquals("30", configurationBO.getString(Constants.CONFIG_SEARCH_RESULTS_PER_PAGE));
    }

    private static List<ConfigurationsDTO> validate(
            ConfigurationBO configurationBO, String key, String value) {
        return configurationBO.validate(List.of(new ConfigurationsDTO(key, value)), true, 1);
    }

    /** The library has its own result limit and page size, different from the global ones. */
    private static ConfigurationBO configurationBO(boolean managed) {
        ConfigurationsDAO configurationsDAO = mock(ConfigurationsDAO.class);
        when(configurationsDAO.list())
                .thenAnswer(
                        invocation ->
                                Constants.GLOBAL_SCHEMA.equals(SchemaThreadLocal.get())
                                        ? List.of(
                                                integer("search.result_limit", "6000"),
                                                integer("search.results_per_page", "25"),
                                                new ConfigurationsDTO(
                                                        "general.multi_schema", "true"))
                                        : List.of(
                                                integer("search.result_limit", "50"),
                                                integer("search.results_per_page", "30")));

        ConfigurationBO configurationBO = new ConfigurationBO();
        configurationBO.setConfigurationsDAO(configurationsDAO);
        configurationBO.setServerConfigurationsProperties(
                new ServerConfigurationsProperties(managed));

        return configurationBO;
    }

    private static ConfigurationsDTO integer(String key, String value) {
        ConfigurationsDTO config = new ConfigurationsDTO(key, value);
        config.setType("integer");
        config.setRequired(true);

        return config;
    }
}
