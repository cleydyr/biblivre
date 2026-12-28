/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.core.configurations;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.utils.Constants;
import java.math.BigInteger;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ConfigurationBO {
    /** Configurations that affect the whole server rather than one library. */
    private static final Set<String> SERVER_CONFIGURATIONS =
            Set.of(
                    Constants.CONFIG_BACKUP_PATH,
                    Constants.CONFIG_SEARCH_RESULT_LIMIT,
                    Constants.CONFIG_MULTI_SCHEMA);

    static final int MANAGED_MAX_RESULTS_PER_PAGE = 100;

    private ConfigurationsDAO configurationsDAO;

    private ServerConfigurationsProperties serverConfigurationsProperties =
            new ServerConfigurationsProperties(false);

    public String getString(String key) {
        return getValue(key);
    }

    public String getHtml(String key, String schema) {
        String value = getValue(key, schema);

        return StringEscapeUtils.escapeHtml4(value);
    }

    private String getValue(String key, String schema) {
        ConfigurationsDTO config = get(key, schema);

        String value = "";

        if (config != null) {
            value = config.getValue();
        }

        return StringUtils.defaultString(value);
    }

    public String getHtml(String key) {
        String value = getValue(key);

        return StringEscapeUtils.escapeHtml4(value);
    }

    public int getInt(String key) {
        return getInt(key, 0);
    }

    public int getPositiveInt(String key, int def) {
        int ret = getInt(key, def);
        return ret > 0 ? ret : def;
    }

    public int getInt(String key, int def) {
        String value = getValue(key);

        if (StringUtils.isBlank(value)) {
            log.debug("Configuration is empty: {}", key);

            return def;
        }

        String schema = SchemaThreadLocal.get();

        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            log.warn("Configuration is not an integer: {}.{} = {}", schema, key, value);
            return def;
        }
    }

    public float getFloat(String key) {
        String schema = SchemaThreadLocal.get();

        String value = getValue(key);

        try {
            return Float.parseFloat(value.replace(',', '.'));
        } catch (Exception e) {
            log.warn("Configuration is not a float: {}.{} = {}", schema, key, value);
            return 0.0f;
        }
    }

    public boolean getBoolean(String key) {
        String value = getValue(key);

        return value.equals("true");
    }

    public List<Integer> getIntArray(String key, String def) {
        String value = getValue(key);

        if (StringUtils.isBlank(value)) {
            value = def;
        }

        try {
            return stringToIntArray(value);
        } catch (Exception e) {
            return stringToIntArray(def);
        }
    }

    private List<Integer> stringToIntArray(String string) {
        String[] array = string.split(",");

        List<Integer> list = new ArrayList<>(array.length);

        for (String val : array) {
            list.add(Integer.valueOf(val));
        }

        return list;
    }

    public boolean isMultipleSchemasEnabled() {
        return SchemaThreadLocal.withGlobalSchema(() -> getBoolean(Constants.CONFIG_MULTI_SCHEMA));
    }

    /** Whether the current library is kept from seeing and changing the server configurations. */
    public boolean areServerConfigurationsLocked() {
        return serverConfigurationsProperties.managed()
                && !Constants.GLOBAL_SCHEMA.equals(SchemaThreadLocal.get());
    }

    private boolean isLocked(String key) {
        return SERVER_CONFIGURATIONS.contains(key) && areServerConfigurationsLocked();
    }

    private boolean exceedsManagedResultsPerPage(ConfigurationsDTO config) {
        if (!config.getKey().equals(Constants.CONFIG_SEARCH_RESULTS_PER_PAGE)
                || !areServerConfigurationsLocked()
                || !StringUtils.isNumeric(config.getValue())) {
            return false;
        }

        return new BigInteger(config.getValue())
                        .compareTo(BigInteger.valueOf(MANAGED_MAX_RESULTS_PER_PAGE))
                > 0;
    }

    public List<ConfigurationsDTO> validate(
            List<ConfigurationsDTO> configs,
            boolean multipleSchemasEnabled,
            long countEnabledSchemas)
            throws ValidationException {
        List<ConfigurationsDTO> validConfigs = new ArrayList<>(configs.size());
        ValidationException e = new ValidationException("error.form_invalid_values");
        boolean errors = false;

        String schema = SchemaThreadLocal.get();

        for (ConfigurationsDTO config : configs) {
            if (isLocked(config.getKey())) {
                // A page opened before the lock still sends these, unchanged.
                if (!getValue(config.getKey()).equals(config.getValue())) {
                    errors = true;
                    e.addError(
                            config.getKey(),
                            "administration.configurations.error.managed_by_server");
                }

                continue;
            }

            if (config.getKey().equals(Constants.CONFIG_MULTI_SCHEMA)
                    && config.getValue().equals("false")) {

                if (!schema.equals(Constants.GLOBAL_SCHEMA) && multipleSchemasEnabled) {
                    errors = true;
                    e.addError(
                            config.getKey(),
                            "multi_schema.error.disable_multi_schema_outside_global");
                    continue;
                }

                if (countEnabledSchemas > 1) {
                    errors = true;
                    e.addError(
                            config.getKey(),
                            "multi_schema.error.disable_multi_schema_schema_count");
                    continue;
                }

                validConfigs.add(config);
            }

            ConfigurationsDTO currentConfig = get(config.getKey());

            if (currentConfig == null) {
                config.setType("string");
                config.setRequired(false);
            } else if (currentConfig.getValue().equals(config.getValue())) {
                continue;
            } else {
                config.setType(currentConfig.getType());
                config.setRequired(currentConfig.isRequired());
            }

            String validationError = config.validate();
            if (validationError != null) {
                errors = true;
                e.addError(config.getKey(), validationError);
            } else if (exceedsManagedResultsPerPage(config)) {
                errors = true;
                e.addError(
                        config.getKey(),
                        "administration.configurations.error.too_many_results_per_page");
            } else {
                validConfigs.add(config);
            }
        }

        if (errors) {
            throw e;
        }

        return validConfigs;
    }

    public void save(List<ConfigurationsDTO> configs, int loggedUser) {
        ConfigurationsDTO multiSchemaConfig = null;

        for (Iterator<ConfigurationsDTO> it = configs.iterator(); it.hasNext(); ) {
            ConfigurationsDTO configDto = it.next();
            if (configDto.getKey().equals(Constants.CONFIG_MULTI_SCHEMA)) {
                multiSchemaConfig = configDto;
                it.remove();
                break;
            }
        }

        if (multiSchemaConfig != null) {
            final ConfigurationsDTO finalMultiSchemaConfig = multiSchemaConfig;

            SchemaThreadLocal.withGlobalSchema(
                    () -> {
                        List<ConfigurationsDTO> multiSchemaList = new ArrayList<>();

                        multiSchemaList.add(finalMultiSchemaConfig);

                        configurationsDAO.save(multiSchemaList, loggedUser);

                        Map<String, ConfigurationsDTO> map = getMap();

                        map.put(finalMultiSchemaConfig.getKey(), finalMultiSchemaConfig);

                        return null;
                    });
        }

        if (configurationsDAO.save(configs, loggedUser)) {
            Map<String, ConfigurationsDTO> map = getMap();

            for (ConfigurationsDTO config : configs) {
                map.put(config.getKey(), config);
            }
        }
    }

    public void save(ConfigurationsDTO config, int loggedUser) {
        save(List.of(config), loggedUser);
    }

    private String getValue(String key) {
        ConfigurationsDTO config = get(key);

        String value = "";

        if (config != null) {
            value = config.getValue();
        }

        return StringUtils.defaultString(value);
    }

    private ConfigurationsDTO get(String key) {
        String schema = SchemaThreadLocal.requireSchema();

        if (isLocked(key)) {
            // Ignores a value the library saved before the lock or brought in with a backup.
            return SchemaThreadLocal.withGlobalSchema(() -> get(key));
        }

        Map<String, ConfigurationsDTO> map = getMap();

        ConfigurationsDTO config = map.get(key);

        if (config == null) {
            if (schema.equals(Constants.GLOBAL_SCHEMA)) {
                return null;
            }

            return SchemaThreadLocal.withGlobalSchema(() -> get(key));
        }

        return config;
    }

    private ConfigurationsDTO get(String key, String schema) {
        Map<String, ConfigurationsDTO> map = getMap();

        ConfigurationsDTO config = map.get(key);

        if (config == null) {
            if (schema.equals(Constants.GLOBAL_SCHEMA)) {
                return null;
            }

            return SchemaThreadLocal.withGlobalSchema(() -> get(key));
        }

        return config;
    }

    private Map<String, ConfigurationsDTO> getMap() {
        List<ConfigurationsDTO> configs = configurationsDAO.list();

        Map<String, ConfigurationsDTO> map = new HashMap<>(configs.size());

        for (ConfigurationsDTO config : configs) {
            map.put(config.getKey(), config);
        }

        return map;
    }

    @Autowired
    public void setConfigurationsDAO(ConfigurationsDAO configurationsDAO) {
        this.configurationsDAO = configurationsDAO;
    }

    @Autowired
    public void setServerConfigurationsProperties(
            ServerConfigurationsProperties serverConfigurationsProperties) {
        this.serverConfigurationsProperties = serverConfigurationsProperties;
    }
}
