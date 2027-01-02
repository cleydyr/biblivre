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
package biblivre.core.schemas;

import biblivre.administration.setup.State;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.Updates;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.configurations.ConfigurationsDTO;
import biblivre.core.utils.Constants;
import biblivre.login.InitialAdminPassword;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class SchemaBO {
    private SchemaDAO schemaDAO;

    private Updates updates;

    private InitialAdminPassword initialAdminPassword;

    private Resource databaseTemplate;

    private static final Collection<String> SCHEMA_BLACKLIST =
            Set.of("schema", "public", "template", "bib4template", "DigitalMediaController");

    private static final Predicate<String> SCHEMA_VALID =
            Pattern.compile("([a-zA-Z0-9_]+)").asMatchPredicate();
    private ConfigurationBO configurationBO;

    public boolean isNotLoaded(String schema) {
        return !isLoaded(schema);
    }

    public SchemaDTO getSchema(String schema) {
        for (SchemaDTO dto : getSchemas()) {
            if (dto.getSchema().equals(schema)) {
                return dto;
            }
        }

        return null;
    }

    public long countEnabledSchemas() {
        return getSchemas().stream().filter(Predicate.not(SchemaDTO::isDisabled)).count();
    }

    public Set<SchemaDTO> getSchemas() {
        return SchemaThreadLocal.withGlobalSchema(
                () -> {
                    Set<SchemaDTO> schemas = schemaDAO.list();

                    if (schemas.isEmpty()) {
                        schemas = Set.of(new SchemaDTO(Constants.SINGLE_SCHEMA, "Biblivre V"));
                    }

                    return schemas;
                });
    }

    public Set<String> getEnabledSchemasList() {
        Set<String> set = new HashSet<>();
        for (SchemaDTO schema : getSchemas()) {
            if (!schema.isDisabled()) {
                set.add(schema.getSchema());
            }
        }

        return set;
    }

    public boolean isLoaded(String schema) {
        if (StringUtils.isBlank(schema)) {
            return false;
        }

        if (schema.equals(Constants.GLOBAL_SCHEMA)) {
            return true;
        }

        for (SchemaDTO dto : getSchemas()) {
            if (schema.equals(dto.getSchema())) {
                return !dto.isDisabled();
            }
        }

        return false;
    }

    /** PostgreSQL cuts longer names, and the shorter name may be another library's. */
    private static final int MAX_NAME_LENGTH = 63;

    public static boolean isInvalidName(String name) {
        if (StringUtils.isBlank(name)) {
            return true;
        }

        if (name.length() > MAX_NAME_LENGTH) {
            return true;
        }

        if (name.startsWith("pg")) {
            return true;
        }

        if (SCHEMA_BLACKLIST.contains(name)) {
            return true;
        }

        return !SCHEMA_VALID.test(name);
    }

    public boolean disable(SchemaDTO dto) {
        return SchemaThreadLocal.withGlobalSchema(
                () -> {
                    dto.setDisabled(true);

                    return schemaDAO.save(dto);
                });
    }

    public boolean enable(SchemaDTO dto) {
        return SchemaThreadLocal.withGlobalSchema(
                () -> {
                    dto.setDisabled(false);

                    return schemaDAO.save(dto);
                });
    }

    public boolean deleteSchema(SchemaDTO dto) {
        return SchemaThreadLocal.withGlobalSchema(() -> schemaDAO.delete(dto));
    }

    public boolean exists(String schema) {
        return SchemaThreadLocal.withGlobalSchema(() -> schemaDAO.exists(schema));
    }

    public boolean createSchema(SchemaDTO dto, boolean addToGlobal, String subtitleParam) {
        boolean success =
                SchemaThreadLocal.withGlobalSchema(
                        () -> schemaDAO.createSchema(dto, addToGlobal, databaseTemplate));

        if (success) {
            State.finish();

            SchemaThreadLocal.withSchema(
                    dto.getSchema(),
                    () -> {
                        configurationBO.save(
                                new ConfigurationsDTO(Constants.CONFIG_TITLE, dto.getName()),
                                dto.getCreatedBy());
                        configurationBO.save(
                                new ConfigurationsDTO(Constants.CONFIG_SUBTITLE, subtitleParam),
                                dto.getCreatedBy());
                    });

            // The SQL template stops before later schema upgrades. Run them for this library.
            updates.schemaUpdate(dto.getSchema());

            SchemaThreadLocal.withSchema(
                    dto.getSchema(),
                    () ->
                            initialAdminPassword
                                    .replaceShippedPasswords()
                                    .ifPresent(dto::setInitialAdminPassword));
        }

        return success;
    }

    @Autowired
    public void setSchemaDAO(SchemaDAO schemaDAO) {
        this.schemaDAO = schemaDAO;
    }

    @Autowired
    public void setUpdates(Updates updates) {
        this.updates = updates;
    }

    @Autowired
    public void setInitialAdminPassword(InitialAdminPassword initialAdminPassword) {
        this.initialAdminPassword = initialAdminPassword;
    }

    @Value("classpath:META-INF/sql/biblivre-template.sql")
    public void setDatabaseTemplate(Resource databaseTemplate) {
        this.databaseTemplate = databaseTemplate;
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }
}
