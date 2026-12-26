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

import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.enums.RecordType;
import biblivre.cataloging.search.SearchDTO;
import biblivre.core.AbstractDAO;
import biblivre.core.DTOCollection;
import biblivre.core.PagingDTO;
import biblivre.core.PreparedStatementUtil;
import biblivre.core.SqlParts;
import biblivre.core.enums.SearchMode;
import biblivre.core.exceptions.DAOException;
import biblivre.marc.MaterialType;
import biblivre.record.RecordDataJDBCDAO;
import java.lang.reflect.Constructor;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.CharUtils;
import org.apache.commons.lang3.StringUtils;
import org.marc4j.MarcException;
import org.springframework.stereotype.Service;

@Service("recordDAO")
@Slf4j
public class RecordDAOImpl extends AbstractDAO implements RecordDAO {
    /**
     * Databases whose records may be suggested to anyone. The trash is left out because a private
     * record that was deleted is there and can no longer be told apart from the others.
     */
    private static final String UNRESTRICTED_DATABASES_CONDITION =
            "database in ('" + RecordDatabase.MAIN + "', '" + RecordDatabase.WORK + "')";

    @Override
    public boolean save(RecordDTO dto) {
        return withTransactionContext(
                con -> {
                    int id = getNextSerial(dto.getRecordType() + "_records_id_seq");

                    dto.setId(id);

                    String sql =
                            "INSERT INTO "
                                    + dto.getRecordType()
                                    + "_records "
                                    + "(id, iso2709, material, database, created_by) "
                                    + "VALUES (?, ?, ?, ?, ?); ";

                    PreparedStatement pst = con.prepareStatement(sql);

                    PreparedStatementUtil.setAllParameters(
                            pst,
                            id,
                            dto.getUTF8Iso2709(),
                            dto.getMaterialType().toString(),
                            dto.getRecordDatabase().toString(),
                            dto.getCreatedBy());

                    pst.executeUpdate();

                    RecordDataJDBCDAO.insertRecordData(con, dto);

                    return true;
                });
    }

    @Override
    public boolean update(RecordDTO dto) {
        return withTransactionContext(
                con -> {
                    String sql =
                            "UPDATE "
                                    + dto.getRecordType()
                                    + "_records "
                                    + "SET iso2709 = ?, material = ?, modified = now(), modified_by = ? "
                                    + "WHERE id = ?;";

                    PreparedStatement pst = con.prepareStatement(sql);

                    PreparedStatementUtil.setAllParameters(
                            pst,
                            dto.getUTF8Iso2709(),
                            dto.getMaterialType().toString(),
                            dto.getModifiedBy(),
                            dto.getId());

                    pst.executeUpdate();

                    RecordDataJDBCDAO.updateRecordData(con, dto);

                    return true;
                });
    }

    @Override
    public boolean listContainsPrivateRecord(Set<Integer> ids, RecordType recordType) {
        return withTransactionContext(
                con -> {
                    String sql =
                            "SELECT count(*) as total FROM "
                                    + recordType
                                    + "_records "
                                    + "WHERE database = ? AND id IN ("
                                    + StringUtils.repeat("?", ", ", ids.size())
                                    + ");";

                    int i = 1;
                    PreparedStatement pst = con.prepareStatement(sql);
                    pst.setString(i++, RecordDatabase.PRIVATE.toString());

                    for (Integer id : ids) {
                        pst.setInt(i++, id);
                    }

                    ResultSet rs = pst.executeQuery();
                    if (rs.next()) {
                        return rs.getInt("total") > 0;
                    }

                    return false;
                });
    }

    @Override
    public boolean moveRecords(
            Set<Integer> ids, int modifiedBy, RecordDatabase database, RecordType recordType) {
        return withTransactionContext(
                con -> {
                    String sql =
                            "UPDATE "
                                    + recordType
                                    + "_records "
                                    + "SET database = ?, modified = now(), modified_by = ? "
                                    + "WHERE id IN ("
                                    + StringUtils.repeat("?", ", ", ids.size())
                                    + ");";

                    int i = 1;
                    PreparedStatement pst = con.prepareStatement(sql);
                    pst.setString(i++, database.toString());
                    pst.setInt(i++, modifiedBy);

                    for (Integer id : ids) {
                        pst.setInt(i++, id);
                    }

                    pst.executeUpdate();

                    if (recordType == RecordType.BIBLIO) {
                        String holdingSQL =
                                """
                                        UPDATE biblio_holdings SET database = B.database
                                        FROM biblio_records B
                                        WHERE biblio_holdings.record_id = B.id
                                        AND biblio_holdings.database <> B.database""";

                        con.createStatement().executeUpdate(holdingSQL);
                    }

                    return true;
                });
    }

    @Override
    public boolean delete(RecordDTO dto) {
        try (Connection con = datasource.getConnection()) {
            String sql = "DELETE FROM " + dto.getRecordType() + "_records " + "WHERE id = ?;";

            PreparedStatement pst = con.prepareStatement(sql);
            pst.setInt(1, dto.getId());

            pst.executeUpdate();

            RecordDataJDBCDAO.deleteRecordData(con, dto);

            return true;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    @Override
    public Integer count(SearchDTO search) {
        if (search == null) {
            log.warn("SearchDTO is null");

            return 0;
        }

        boolean useDatabase = false;
        boolean useMaterialType = false;
        boolean reservedOnly = false;

        if (search.getQuery() != null) {
            useDatabase = search.getQuery().getDatabase() != null;
            useMaterialType = search.getQuery().getMaterialType() != MaterialType.ALL;
            reservedOnly = search.getQuery().isReservedOnly();
        }

        try (Connection con = datasource.getConnection()) {
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT count(*) as total FROM ")
                    .append(search.getRecordType())
                    .append("_records WHERE 1 = 1 ");

            if (useDatabase) {
                sql.append("AND database = ? ");
            }

            if (useMaterialType) {
                sql.append("AND material = ? ");
            }

            if (reservedOnly) {
                sql.append(
                        "AND id in (SELECT DISTINCT record_id FROM reservations WHERE expires > localtimestamp) ");
            }

            PreparedStatement pst = con.prepareStatement(sql.toString());

            int index = 1;

            if (useDatabase) {
                pst.setString(index++, search.getQuery().getDatabase().toString());
            }

            if (useMaterialType) {
                pst.setString(index, search.getQuery().getMaterialType().toString());
            }

            ResultSet rs = pst.executeQuery();

            if (rs.next()) {
                return rs.getInt("total");
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }

        return 0;
    }

    @Override
    public Map<Integer, RecordDTO> map(Set<Integer> ids, RecordType recordType) {
        Map<Integer, RecordDTO> map = new HashMap<>();

        try (Connection con = datasource.getConnection()) {
            String sql =
                    "SELECT * FROM "
                            + recordType
                            + "_records "
                            + "WHERE id in ("
                            + StringUtils.repeat("?", ", ", ids.size())
                            + ");";

            PreparedStatement pst = con.prepareStatement(sql);
            int index = 1;
            for (Integer id : ids) {
                pst.setInt(index++, id);
            }

            ResultSet rs = pst.executeQuery();
            while (rs.next()) {
                RecordDTO dto = this.populateDTO(rs, recordType.getRecordClass());
                map.put(dto.getId(), dto);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }

        return map;
    }

    @Override
    public List<RecordDTO> list(int offset, int limit, RecordType recordType) {
        return this.list(offset, limit, null, recordType);
    }

    @Override
    public List<RecordDTO> list(
            int offset, int limit, RecordDatabase database, RecordType recordType) {
        List<RecordDTO> list = new ArrayList<>();

        try (Connection con = datasource.getConnection()) {
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT * FROM ").append(recordType).append("_records ");

            if (database != null) {
                sql.append("WHERE database = ? ");
            }

            sql.append("ORDER BY id ");
            sql.append("OFFSET ? LIMIT ?; ");

            PreparedStatement pst = con.prepareStatement(sql.toString());

            int index = 1;

            if (database != null) {
                pst.setString(index++, database.toString());
            }

            pst.setInt(index++, offset);
            pst.setInt(index, limit);

            ResultSet rs = pst.executeQuery();

            while (rs.next()) {
                try {
                    list.add(this.populateDTO(rs, recordType.getRecordClass()));
                } catch (Exception e) {
                    log.error(e.getMessage(), e);
                }
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }

        return list;
    }

    @Override
    public List<RecordDTO> listByLetter(char letter, int order, RecordType recordType) {
        List<RecordDTO> list = new ArrayList<>();

        try (Connection con = datasource.getConnection()) {
            String sql =
                    "SELECT * FROM "
                            + recordType
                            + "_records R "
                            + "LEFT JOIN "
                            + recordType
                            + "_idx_sort S "
                            + "ON S.record_id = R.id AND S.indexing_group_id = ? "
                            + "WHERE S.phrase ~ ? ORDER BY S.phrase NULLS LAST, R.id ASC;";

            PreparedStatement pst = con.prepareStatement(sql);

            pst.setInt(1, order);
            if (CharUtils.isAsciiAlpha(letter)) {
                pst.setString(2, "^" + Character.toLowerCase(letter));
            } else {
                pst.setString(2, "^[^a-zA-Z]");
            }

            ResultSet rs = pst.executeQuery();

            while (rs.next()) {
                try {
                    list.add(this.populateDTO(rs, recordType.getRecordClass()));
                } catch (Exception e) {
                    log.error(e.getMessage(), e);
                }
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }

        return list;
    }

    @Override
    public Map<Integer, Integer> countSearchResults(SearchDTO search) {
        Map<Integer, Integer> count = new HashMap<>();
        if (search == null) {
            return count;
        }

        if (search.getSearchMode() == SearchMode.LIST_ALL) {
            count.put(0, this.count(search));
            return count;
        }

        RecordType recordType = search.getRecordType();

        SqlParts sqlParts = new SqlParts();
        sqlParts.append("SELECT 0 as indexing_group_id, COUNT(DISTINCT record_id) as total FROM ");
        sqlParts.append(recordType + "_search_results ");
        sqlParts.append("WHERE search_id = ? ", search.getId());
        appendCurrentDatabaseCondition(sqlParts, search);
        sqlParts.append("UNION ");
        sqlParts.append("SELECT indexing_group_id, COUNT(DISTINCT record_id) as total FROM ");
        sqlParts.append(recordType + "_search_results ");
        sqlParts.append("WHERE search_id = ? and indexing_group_id <> 0 ", search.getId());
        appendCurrentDatabaseCondition(sqlParts, search);
        sqlParts.append("GROUP BY indexing_group_id");

        try (Connection con = datasource.getConnection();
                PreparedStatement pst = sqlParts.prepare(con);
                ResultSet rs = pst.executeQuery()) {
            while (rs.next()) {
                count.put(rs.getInt("indexing_group_id"), rs.getInt("total"));
            }

            return count;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    @Override
    public List<RecordDTO> getSearchResults(SearchDTO search) {
        List<RecordDTO> list = new ArrayList<>();

        if (search == null) {
            return list;
        }

        PagingDTO paging = search.getPaging();

        if (paging == null) {
            return list;
        }

        if (search.getSearchMode() == SearchMode.INTELLIGENT) {
            return getIntelligentSearchResults(search, paging);
        }

        boolean useSearchResult = (search.getSearchMode() != SearchMode.LIST_ALL);
        boolean useIndexingGroup = (search.getIndexingGroup() != 0);
        boolean useMaterialType = (search.getQuery().getMaterialType() != MaterialType.ALL);
        boolean useLimit = (paging.getRecordLimit() > 0);
        boolean reservedOnly = search.getQuery().isReservedOnly();

        RecordType recordType = search.getRecordType();

        SqlParts sqlParts = new SqlParts();
        sqlParts.append("SELECT R.*, trim(substr(S.phrase, ignore_chars_count + 1)) as sort FROM ");

        if (useSearchResult) {
            sqlParts.append(recordType + "_records R ");
            sqlParts.append("INNER JOIN ( ");
            sqlParts.append("SELECT DISTINCT record_id FROM " + recordType + "_search_results ");
            sqlParts.append("WHERE search_id = ? ", search.getId());
            appendCurrentDatabaseCondition(sqlParts, search);

            if (useIndexingGroup) {
                sqlParts.append("AND indexing_group_id = ? ", search.getIndexingGroup());
            }

            sqlParts.append("ORDER BY record_id DESC ");

            if (useLimit) {
                sqlParts.append("LIMIT ? ", search.getRecordLimit());
            }

            sqlParts.append(") SR ON SR.record_id = R.id ");
        } else {
            sqlParts.append("(SELECT * FROM " + recordType + "_records ");
            sqlParts.append("WHERE database = ? ", search.getQuery().getDatabase().toString());

            if (useMaterialType) {
                sqlParts.append(
                        "AND material = ? ", search.getQuery().getMaterialType().toString());
            }

            if (reservedOnly) {
                sqlParts.append(
                        "AND id in (SELECT DISTINCT record_id FROM reservations WHERE expires >"
                                + " localtimestamp) ");
            }

            sqlParts.append("ORDER BY id DESC ");

            if (useLimit) {
                sqlParts.append("LIMIT ? ", search.getRecordLimit());
            }

            sqlParts.append(") R ");
        }

        sqlParts.append("LEFT JOIN " + recordType + "_idx_sort S ");
        sqlParts.append("ON S.record_id = R.id AND S.indexing_group_id = ? ", search.getSort());
        sqlParts.append(
                "ORDER BY sort NULLS LAST, R.id ASC OFFSET ? LIMIT ?;",
                paging.getRecordOffset(),
                paging.getRecordsPerPage());

        try (Connection con = datasource.getConnection();
                PreparedStatement pst = sqlParts.prepare(con);
                ResultSet rs = pst.executeQuery()) {
            while (rs.next()) {
                try {
                    list.add(this.populateDTO(rs, recordType.getRecordClass()));
                } catch (MarcException e) {
                    log.error(e.getMessage(), e);
                }
            }

            return list;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    /** Stored results outlive a move, so records that left the searched database are skipped. */
    private static void appendCurrentDatabaseCondition(SqlParts sqlParts, SearchDTO search) {
        sqlParts.append(
                "AND record_id IN (SELECT id FROM "
                        + search.getRecordType()
                        + "_records WHERE database = ?) ",
                search.getQuery().getDatabase().toString());
    }

    /** Pages intelligent-search hits by stored RRF relevance instead of the classic sort phrase. */
    private List<RecordDTO> getIntelligentSearchResults(SearchDTO search, PagingDTO paging) {
        List<RecordDTO> list = new ArrayList<>();
        RecordType recordType = search.getRecordType();
        boolean useIndexingGroup = (search.getIndexingGroup() != 0);
        boolean useLimit = (paging.getRecordLimit() > 0);

        SqlParts sqlParts = new SqlParts();
        sqlParts.append("SELECT R.* FROM " + recordType + "_records R ");
        sqlParts.append("INNER JOIN ( ");
        sqlParts.append("SELECT record_id, MAX(relevance) AS relevance ");
        sqlParts.append("FROM " + recordType + "_search_results ");
        sqlParts.append("WHERE search_id = ? ", search.getId());
        appendCurrentDatabaseCondition(sqlParts, search);

        if (useIndexingGroup) {
            sqlParts.append("AND indexing_group_id = ? ", search.getIndexingGroup());
        }

        sqlParts.append("GROUP BY record_id ");
        sqlParts.append("ORDER BY relevance DESC NULLS LAST, record_id ASC ");

        if (useLimit) {
            sqlParts.append("LIMIT ? ", search.getRecordLimit());
        }

        sqlParts.append(") SR ON SR.record_id = R.id ");
        sqlParts.append(
                "ORDER BY SR.relevance DESC NULLS LAST, R.id ASC OFFSET ? LIMIT ?;",
                paging.getRecordOffset(),
                paging.getRecordsPerPage());

        try (Connection con = datasource.getConnection();
                PreparedStatement pst = sqlParts.prepare(con);
                ResultSet rs = pst.executeQuery()) {
            while (rs.next()) {
                try {
                    list.add(this.populateDTO(rs, recordType.getRecordClass()));
                } catch (MarcException e) {
                    log.error(e.getMessage(), e);
                }
            }
            return list;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    @Override
    public List<String> phraseAutocomplete(
            String datafield,
            String subfield,
            String[] terms,
            int limit,
            boolean startsWith,
            boolean includeRestrictedRecords,
            RecordType recordType) {
        List<String> list = new ArrayList<>();

        if (terms == null || terms.length == 0) {
            return list;
        }

        try (Connection con = datasource.getConnection()) {
            StringBuilder sql = new StringBuilder();

            sql.append("SELECT phrase FROM ").append(recordType).append("_idx_autocomplete ");
            sql.append("WHERE datafield = ? and subfield = ? and word like ? ");

            if (startsWith) {
                sql.append(" and phrase ilike ?");
            } else {
                sql.append(" and phrase not ilike ?");
            }

            if (!includeRestrictedRecords) {
                // Fixed table entries have no record behind them, so they are always visible
                sql.append(" and (record_id is null or record_id in (SELECT id FROM ")
                        .append(recordType)
                        .append("_records WHERE ")
                        .append(UNRESTRICTED_DATABASES_CONDITION)
                        .append("))");
            }

            String completeSQL =
                    "SELECT DISTINCT phrase FROM ( "
                            + StringUtils.repeat(sql.toString(), " INTERSECT ", terms.length)
                            + " ) A ORDER BY A.phrase ASC LIMIT ?";

            PreparedStatement pst = con.prepareStatement(completeSQL);

            int index = 1;

            for (String term : terms) {
                pst.setString(index++, datafield);
                pst.setString(index++, subfield);
                pst.setString(index++, term + "%");
                pst.setString(index++, terms[0] + "%");
            }

            pst.setInt(index, limit);

            ResultSet rs = pst.executeQuery();

            while (rs.next()) {
                list.add(rs.getString("phrase"));
            }

            return list;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    @Override
    public DTOCollection<AutocompleteDTO> recordAutocomplete(
            String datafield,
            String subfield,
            String[] terms,
            int limit,
            boolean startsWith,
            boolean includeRestrictedRecords,
            RecordType recordType) {
        DTOCollection<AutocompleteDTO> list = new DTOCollection<>();

        if (terms == null || terms.length == 0) {
            return list;
        }

        try (Connection con = datasource.getConnection()) {
            StringBuilder sql = new StringBuilder();

            sql.append("SELECT record_id, phrase FROM ")
                    .append(recordType)
                    .append("_idx_autocomplete ");
            sql.append("WHERE datafield = ? and subfield = ? and word like ? ");

            if (startsWith) {
                sql.append(" and phrase ilike ?");
            } else {
                sql.append(" and phrase not ilike ?");
            }

            String completeSQL =
                    "SELECT DISTINCT A.record_id, A.phrase, R.iso2709 FROM ( "
                            + StringUtils.repeat(sql.toString(), " INTERSECT ", terms.length)
                            + " ) A "
                            + "INNER JOIN "
                            + recordType
                            + "_records R ON A.record_id = R.id "
                            + (includeRestrictedRecords
                                    ? ""
                                    : "WHERE R." + UNRESTRICTED_DATABASES_CONDITION + " ")
                            + "ORDER BY A.phrase ASC LIMIT ?";

            PreparedStatement pst = con.prepareStatement(completeSQL);

            int index = 1;

            for (String term : terms) {
                pst.setString(index++, datafield);
                pst.setString(index++, subfield);
                pst.setString(index++, term + "%");
                pst.setString(index++, terms[0] + "%");
            }

            pst.setInt(index, limit);

            ResultSet rs = pst.executeQuery();

            while (rs.next()) {
                list.add(this.populateAutocompleteDTO(rs));
            }

            return list;
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    protected RecordDTO populateDTO(ResultSet rs, Class<? extends RecordDTO> recordClass)
            throws Exception {
        Constructor<? extends RecordDTO> constructor = recordClass.getConstructor();

        RecordDTO dto = constructor.newInstance();

        try {
            dto.setIso2709(rs.getBytes("iso2709"));
        } catch (MarcException e) {
            throw new MarcException(
                    "Unreadable ISO 2709 data in %s %d"
                            .formatted(recordClass.getSimpleName(), rs.getInt("id")),
                    e);
        }

        dto.setCreated(rs.getTimestamp("created"));
        dto.setCreatedBy(rs.getInt("created_by"));
        dto.setModified(rs.getTimestamp("modified"));
        dto.setModifiedBy(rs.getInt("modified_by"));
        dto.setMaterialType(MaterialType.fromString(rs.getString("material")));
        dto.setRecordDatabase(RecordDatabase.fromString(rs.getString("database")));
        dto.setId(rs.getInt("id"));

        return dto;
    }

    protected AutocompleteDTO populateAutocompleteDTO(ResultSet rs) throws SQLException {
        AutocompleteDTO dto = new AutocompleteDTO();

        RecordDTO rdto = new RecordDTO();

        rdto.setIso2709(rs.getBytes("iso2709"));

        dto.setPhrase(rs.getString("phrase"));
        dto.setRecord(rdto);
        dto.setRecordId(rdto.getId());

        return dto;
    }
}
