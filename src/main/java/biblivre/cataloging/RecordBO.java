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
package biblivre.cataloging;

import biblivre.administration.permissions.PermissionBO;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.enums.RecordType;
import biblivre.cataloging.search.SearchDTO;
import biblivre.core.AbstractBO;
import biblivre.core.DTOCollection;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.exceptions.ValidationException;
import biblivre.core.file.DiskFile;
import biblivre.core.utils.TextUtils;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaEncodingUtil;
import biblivre.marc.Iso2709;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.marc4j.MarcStreamWriter;
import org.springframework.beans.factory.annotation.Autowired;

@Slf4j
public abstract class RecordBO extends AbstractBO {

    protected RecordDAO recordDAO;
    private DigitalMediaBO digitalMediaBO;
    protected ConfigurationBO configurationBO;

    public static final int FULL = 1;
    public static final int MARC_INFO = 1 << 1;
    public static final int HOLDING_INFO = 1 << 2;
    public static final int HOLDING_LIST = 1 << 3;
    public static final int ATTACHMENTS_LIST = 1 << 6;

    public RecordDTO get(int id) {
        Set<Integer> ids = new HashSet<>();

        ids.add(id);

        return this.map(ids).get(id);
    }

    public RecordDTO get(int id, int mask) {
        Set<Integer> ids = new HashSet<>();
        ids.add(id);

        return this.map(ids, mask).get(id);
    }

    public Map<Integer, RecordDTO> map(Set<Integer> ids) {
        return this.recordDAO.map(ids, getRecordType());
    }

    public Map<Integer, RecordDTO> map(Set<Integer> ids, int mask) {
        Map<Integer, RecordDTO> map = this.recordDAO.map(ids, getRecordType());

        for (RecordDTO dto : map.values()) {
            this.populateDetails(dto, mask);
        }

        return map;
    }

    public List<RecordDTO> list(int offset, int limit) {
        return this.recordDAO.list(offset, limit, getRecordType());
    }

    public List<RecordDTO> listByLetter(char letter, int order) {
        return this.populateDetails(
                this.recordDAO.listByLetter(letter, order, getRecordType()), RecordBO.MARC_INFO);
    }

    public boolean save(RecordDTO dto) {
        return this.recordDAO.save(dto);
    }

    public boolean update(RecordDTO dto) {
        return this.recordDAO.update(dto);
    }

    public boolean moveRecords(
            Set<Integer> ids,
            RecordDatabase recordDatabase,
            int modifiedBy,
            AuthorizationPoints authorizationPoints) {
        if (recordDatabase == RecordDatabase.PRIVATE || listContainsPrivateRecord(ids)) {
            authorize("cataloging.bibliographic", "private_database_access", authorizationPoints);
        }

        return this.recordDAO.moveRecords(ids, modifiedBy, recordDatabase, getRecordType());
    }

    public boolean listContainsPrivateRecord(Set<Integer> ids) {
        return this.recordDAO.listContainsPrivateRecord(ids, getRecordType());
    }

    public DiskFile createExportFile(Set<Integer> ids, AuthorizationPoints authorizationPoints) {
        Map<Integer, RecordDTO> records = this.map(ids);

        records.values().stream()
                .map(RecordDTO::getRecordDatabase)
                .distinct()
                .forEach(database -> authorizeReading(database, authorizationPoints));

        try {
            File marcFile = File.createTempFile("biblivre", ".mrc");

            try (OutputStream out = Files.newOutputStream(marcFile.toPath())) {
                MarcStreamWriter writer = new MarcStreamWriter(out, StandardCharsets.UTF_8.name());

                for (RecordDTO dto : records.values()) {
                    writer.write(Iso2709.sanitize(dto.getRecord()));
                }

                writer.close();

                return new DiskFile(marcFile, "x-download");
            }
        } catch (Exception e) {
            log.error(e.getMessage(), e);
        }

        return null;
    }

    public boolean delete(RecordDTO dto) {
        return this.recordDAO.delete(dto);
    }

    public Integer count() {
        SearchDTO search = new SearchDTO(getRecordType());

        return this.count(search);
    }

    private Integer count(SearchDTO search) {
        return this.recordDAO.count(search);
    }

    public List<RecordDTO> populateDetails(List<RecordDTO> list, int mask) {
        for (RecordDTO rdto : list) {
            this.populateDetails(rdto, mask);
        }

        return list;
    }

    public List<String> phraseAutocomplete(
            String datafield,
            String subfield,
            String query,
            AuthorizationPoints authorizationPoints) {
        String[] searchTerms = TextUtils.prepareAutocomplete(query);

        boolean includeRestrictedRecords = canAccessPrivateDatabase(authorizationPoints);

        List<String> listA =
                this.recordDAO.phraseAutocomplete(
                        datafield,
                        subfield,
                        searchTerms,
                        10,
                        true,
                        includeRestrictedRecords,
                        getRecordType());
        List<String> listB =
                this.recordDAO.phraseAutocomplete(
                        datafield,
                        subfield,
                        searchTerms,
                        5,
                        false,
                        includeRestrictedRecords,
                        getRecordType());

        listA.addAll(listB);

        return listA;
    }

    public DTOCollection<AutocompleteDTO> recordAutocomplete(
            String datafield,
            String subfield,
            String query,
            AuthorizationPoints authorizationPoints) {
        String[] searchTerms = TextUtils.prepareAutocomplete(query);

        boolean includeRestrictedRecords = canAccessPrivateDatabase(authorizationPoints);

        DTOCollection<AutocompleteDTO> listA =
                this.recordDAO.recordAutocomplete(
                        datafield,
                        subfield,
                        searchTerms,
                        10,
                        true,
                        includeRestrictedRecords,
                        getRecordType());
        DTOCollection<AutocompleteDTO> listB =
                this.recordDAO.recordAutocomplete(
                        datafield,
                        subfield,
                        searchTerms,
                        5,
                        false,
                        includeRestrictedRecords,
                        getRecordType());

        listA.addAll(listB);

        return listA;
    }

    private static boolean canAccessPrivateDatabase(AuthorizationPoints authorizationPoints) {
        return authorizationPoints != null
                && authorizationPoints.isAllowed(
                        "cataloging.bibliographic", "private_database_access");
    }

    public void addAttachment(
            int recordId,
            String uri,
            String description,
            Integer userId,
            AuthorizationPoints authorizationPoints) {
        RecordDTO recordDTO = getAuthorized(recordId, authorizationPoints);

        recordDTO.addAttachment(uri, description);

        recordDTO.setModifiedBy(userId);

        update(recordDTO);
    }

    /**
     * Takes an attachment off a record, and deletes its file if nothing else uses it. Fails without
     * changing anything if the record has no such attachment, since the URI comes from the request.
     */
    public void removeAttachment(
            Integer recordId,
            String uri,
            String description,
            Integer userId,
            AuthorizationPoints authorizationPoints) {
        RecordDTO dto = getAuthorized(recordId, authorizationPoints);

        if (!dto.removeAttachment(uri, description)) {
            throw new ValidationException("cataloging.error.attachment_not_found");
        }

        dto.setModifiedBy(userId);

        this.update(dto);

        DigitalMediaEncodingUtil.findEncodedId(uri).ifPresent(digitalMediaBO::deleteIfUnused);
    }

    /** The stored record, if there is one and its database may be accessed. */
    private RecordDTO getAuthorized(int recordId, AuthorizationPoints authorizationPoints) {
        RecordDTO dto = get(recordId);

        if (dto == null) {
            throw new ValidationException("cataloging.error.record_not_found");
        }

        authorizeReading(dto.getRecordDatabase(), authorizationPoints);

        return dto;
    }

    public abstract void populateDetails(RecordDTO record, int mask);

    public abstract RecordType getRecordType();

    /** Only the main and work databases may be read without a permission of their own. */
    public void authorizeReading(
            RecordDatabase recordDatabase, AuthorizationPoints authorizationPoints) {
        if (recordDatabase == RecordDatabase.PRIVATE) {
            authorize("cataloging.bibliographic", "private_database_access", authorizationPoints);
        } else if (recordDatabase == RecordDatabase.TRASH) {
            authorize(getAuthorizationModule(), "trash_database_access", authorizationPoints);
        }
    }

    /** For actions shared by the catalogs, which are open to who may save in any of them. */
    public void authorizeSaving(AuthorizationPoints authorizationPoints) {
        authorize(getAuthorizationModule(), "save", authorizationPoints);
    }

    private String getAuthorizationModule() {
        return switch (getRecordType()) {
            case AUTHORITIES -> "cataloging.authorities";
            case VOCABULARY -> "cataloging.vocabulary";
            case BIBLIO, HOLDING -> "cataloging.bibliographic";
        };
    }

    public RecordDTO open(int id, AuthorizationPoints authorizationPoints) {
        RecordDTO dto = get(id);

        if (dto == null) {
            return null;
        }

        authorizeReading(dto.getRecordDatabase(), authorizationPoints);

        populateDetails(dto, RecordBO.MARC_INFO | RecordBO.HOLDING_INFO | RecordBO.HOLDING_LIST);
        return dto;
    }

    /**
     * Saves a new record, or updates the stored one with the same id. What the record says about
     * itself comes from the request, so an update is authorized by the database the stored record
     * is in, and a record of another catalog, which would be written to that catalog's table, is
     * refused.
     */
    public boolean saveOrUpdate(
            RecordDTO recordDTO, int loggedUserId, AuthorizationPoints authorizationPoints) {
        if (recordDTO.getRecordType() != getRecordType()) {
            throw new ValidationException("error.invalid_parameters");
        }

        if (recordDTO.getRecordDatabase() == RecordDatabase.PRIVATE) {
            authorize("cataloging.bibliographic", "private_database_access", authorizationPoints);
        }

        boolean success;

        if (recordDTO.isNew()) {
            recordDTO.setCreatedBy(loggedUserId);

            success = save(recordDTO);
        } else {
            getAuthorized(recordDTO.getId(), authorizationPoints);

            recordDTO.setModifiedBy(loggedUserId);

            success = update(recordDTO);
        }

        return success;
    }

    public boolean delete(
            RecordDTO dto, int loggedUserId, AuthorizationPoints authorizationPoints) {
        RecordDatabase recordDatabase = dto.getRecordDatabase();

        if (recordDatabase == RecordDatabase.PRIVATE) {
            authorize("cataloging.bibliographic", "private_database_access", authorizationPoints);
        }

        dto.setModifiedBy(loggedUserId);

        boolean success;

        if (recordDatabase == RecordDatabase.TRASH) {
            success = this.recordDAO.delete(dto);
        } else {
            Set<Integer> ids = new HashSet<>();

            ids.add(dto.getId());

            success =
                    this.recordDAO.moveRecords(
                            ids, loggedUserId, RecordDatabase.TRASH, getRecordType());
        }
        return success;
    }

    public int count(SearchDTO searchDTO, AuthorizationPoints authorizationPoints) {
        authorizeReading(searchDTO.getQuery().getDatabase(), authorizationPoints);

        return count(searchDTO);
    }

    @Autowired
    public final void setRecordDAO(RecordDAO recordDAO) {
        this.recordDAO = recordDAO;
    }

    @Autowired
    public final void setDigitalMediaBO(DigitalMediaBO digitalMediaBO) {
        this.digitalMediaBO = digitalMediaBO;
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }

    @Autowired
    public final void setPermissionBO(PermissionBO permissionBO) {
        super.setPermissionBO(permissionBO);
    }
}
