package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.indexing.IndexingDAO;
import biblivre.cataloging.authorities.AuthoritiesRecordBO;
import biblivre.cataloging.authorities.AuthorityRecordDTO;
import biblivre.cataloging.authorities.Handler;
import biblivre.cataloging.enums.AutocompleteType;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.enums.RecordType;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.marc.HumanReadableMarcReader;
import biblivre.marc.MaterialType;
import biblivre.marc.RecordStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class AutocompleteVisibilityTest extends AbstractContainerDatabaseTest {
    private static final Set<String> PUBLIC_NAMES = Set.of("Zzyx Catalogada", "Zzyx Em Trabalho");

    @Autowired private AuthoritiesRecordBO authoritiesRecordBO;
    @Autowired private IndexingDAO indexingDAO;
    @Autowired private Handler handler;

    private final List<RecordDTO> records = new ArrayList<>();

    @BeforeEach
    void createRecords() {
        SchemaThreadLocal.setSchema("single");

        save("Zzyx Catalogada", RecordDatabase.MAIN);
        save("Zzyx Em Trabalho", RecordDatabase.WORK);
        save("Zzyx Sigilosa", RecordDatabase.PRIVATE);

        RecordDTO deleted = save("Zzyx Excluida", RecordDatabase.PRIVATE);
        authoritiesRecordBO.moveRecords(
                Set.of(deleted.getId()), RecordDatabase.TRASH, 0, privateAccess());
    }

    @AfterEach
    void deleteRecords() {
        records.forEach(authoritiesRecordBO::delete);
        indexingDAO.reindexAutocompleteFixedTable(RecordType.AUTHORITIES, "100", "a", List.of());
        HandlerContextThreadLocal.remove();
    }

    @Test
    void phrasesOfRestrictedRecordsAreHiddenWithoutPrivateAccess() {
        assertEquals(PUBLIC_NAMES, phrases(null));
        assertEquals(PUBLIC_NAMES, phrases(mock(AuthorizationPoints.class)));
    }

    @Test
    void phrasesOfRestrictedRecordsAreSuggestedWithPrivateAccess() {
        assertEquals(allNames(), phrases(privateAccess()));
    }

    @Test
    void recordsInRestrictedDatabasesAreHiddenWithoutPrivateAccess() {
        assertEquals(PUBLIC_NAMES, recordPhrases(null));
        assertEquals(PUBLIC_NAMES, recordPhrases(mock(AuthorizationPoints.class)));
    }

    @Test
    void recordsInRestrictedDatabasesAreSuggestedWithPrivateAccess() {
        assertEquals(allNames(), recordPhrases(privateAccess()));
    }

    @Test
    void movingARecordToThePrivateDatabaseHidesItAtOnce() {
        authoritiesRecordBO.moveRecords(
                Set.of(records.get(0).getId()), RecordDatabase.PRIVATE, 0, privateAccess());

        assertEquals(Set.of("Zzyx Em Trabalho"), phrases(null));
        assertEquals(Set.of("Zzyx Em Trabalho"), recordPhrases(null));
    }

    @Test
    void fixedTablePhrasesStayVisible() {
        indexingDAO.reindexAutocompleteFixedTable(
                RecordType.AUTHORITIES, "100", "a", List.of("Zzyx Tabela"));

        Set<String> expected = new TreeSet<>(PUBLIC_NAMES);
        expected.add("Zzyx Tabela");

        assertEquals(expected, phrases(null));
    }

    @Test
    void handlerHidesRestrictedPhrasesFromAnonymousRequests() {
        JSONArray data = autocomplete("previous_values", null).getJSONArray("data");

        assertEquals(
                PUBLIC_NAMES, new TreeSet<>(data.toList().stream().map(String::valueOf).toList()));
    }

    @Test
    void handlerReturnsOnlyTheSuggestedFieldOfVisibleRecords() {
        JSONArray data =
                autocomplete("authorities", null).getJSONObject("data").getJSONArray("data");

        Set<String> names = new TreeSet<>();

        for (int i = 0; i < data.length(); i++) {
            JSONObject suggestion = data.getJSONObject(i);
            JSONObject record = suggestion.getJSONObject("record");
            JSONObject fields = record.getJSONObject("json");

            names.add(suggestion.getString("phrase"));

            assertEquals(Set.of("json"), record.keySet());
            assertEquals(Set.of("100"), fields.keySet());
            assertEquals(
                    suggestion.getString("phrase"),
                    fields.getJSONArray("100").getJSONObject(0).getJSONArray("a").getString(0));
        }

        assertEquals(PUBLIC_NAMES, names);
        assertFalse(data.toString().contains("Nota interna"));
    }

    @Test
    void handlerSuggestsRestrictedRecordsWithPrivateAccess() {
        JSONObject json = autocomplete("authorities", privateAccess());

        assertEquals(4, json.getJSONObject("data").getJSONArray("data").length());
        assertNull(json.opt("errors"));
    }

    private JSONObject autocomplete(String type, AuthorizationPoints authorizationPoints) {
        HandlerContext handlerContext = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(handlerContext);

        ExtendedRequest request = mock(ExtendedRequest.class);
        Map.of("q", "zzyx", "datafield", "100", "subfield", "a", "type", type)
                .forEach((key, value) -> when(request.getRequestParameter(key)).thenReturn(value));
        when(request.getString(any())).thenCallRealMethod();
        when(request.getString(any(), any())).thenCallRealMethod();
        when(request.getEnum(AutocompleteType.class, "type", AutocompleteType.DISABLED))
                .thenCallRealMethod();
        when(request.getAuthorizationPoints()).thenReturn(authorizationPoints);

        handler.autocomplete(request, mock(ExtendedResponse.class));

        return handlerContext.getJson();
    }

    private Set<String> phrases(AuthorizationPoints authorizationPoints) {
        return new TreeSet<>(
                authoritiesRecordBO.phraseAutocomplete("100", "a", "zzyx", authorizationPoints));
    }

    private Set<String> recordPhrases(AuthorizationPoints authorizationPoints) {
        Set<String> phrases = new TreeSet<>();

        authoritiesRecordBO
                .recordAutocomplete("100", "a", "zzyx", authorizationPoints)
                .forEach(suggestion -> phrases.add(suggestion.getPhrase()));

        return phrases;
    }

    private static Set<String> allNames() {
        Set<String> names = new TreeSet<>(PUBLIC_NAMES);
        names.add("Zzyx Sigilosa");
        names.add("Zzyx Excluida");
        return names;
    }

    private static AuthorizationPoints privateAccess() {
        AuthorizationPoints authorizationPoints = mock(AuthorizationPoints.class);
        when(authorizationPoints.isAllowed("cataloging.bibliographic", "private_database_access"))
                .thenReturn(true);
        return authorizationPoints;
    }

    private RecordDTO save(String name, RecordDatabase database) {
        String marc =
                """
                000 00000nz  a2200000n  4500
                100 1_|a%s
                670 __|aNota interna
                """
                        .formatted(name);

        AuthorityRecordDTO record = new AuthorityRecordDTO();
        record.setRecord(
                new HumanReadableMarcReader(marc, MaterialType.AUTHORITIES, RecordStatus.NEW)
                        .next());
        record.setMaterialType(MaterialType.AUTHORITIES);
        record.setRecordDatabase(database);
        authoritiesRecordBO.save(record);
        records.add(record);

        return record;
    }
}
