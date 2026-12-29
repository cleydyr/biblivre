package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.enums.ActionResult;
import biblivre.core.schemas.SchemaBO;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class BackupHandlerTest {

    private Handler handler;
    private BackupBO backupBO;
    private HandlerContext handlerContext;

    @BeforeEach
    void setUp() {
        backupBO = mock(BackupBO.class);
        handler = new Handler();
        handler.setBackupBO(backupBO);

        handlerContext = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(handlerContext);
    }

    @AfterEach
    void tearDown() {
        HandlerContextThreadLocal.remove();
    }

    @Test
    void backup_startsTheJobInTheBackgroundAndReturnsAtOnce() throws Exception {
        BackupDTO dto = backupDto();
        when(backupBO.get(7)).thenReturn(dto);
        when(backupBO.startBackup(dto)).thenReturn(true);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(7);

        handler.backup(request, mock(ExtendedResponse.class));

        verify(backupBO).startBackup(dto);
        verify(backupBO, never()).backup(dto);
        assertTrue(StringUtils.isBlank(handler.getMessage().getText()));
    }

    @Test
    void backup_whenAnotherBackupIsRunning_warns() {
        BackupDTO dto = backupDto();
        when(backupBO.get(7)).thenReturn(dto);
        when(backupBO.startBackup(dto)).thenReturn(false);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(7);

        handler.backup(request, mock(ExtendedResponse.class));

        assertEquals(ActionResult.WARNING, handler.getMessage().getLevel());
        assertEquals(
                "administration.maintenance.backup.error.already_running",
                handler.getMessage().getText());
    }

    @Test
    void backup_whenAlreadyStarted_doesNotStartItAgain() {
        BackupDTO dto = backupDto();
        dto.setCurrentStep(2);
        when(backupBO.get(7)).thenReturn(dto);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(7);

        handler.backup(request, mock(ExtendedResponse.class));

        assertEquals(ActionResult.ERROR, handler.getMessage().getLevel());
        verify(backupBO, never()).startBackup(dto);
    }

    @Test
    void progress_whenTheJobFailed_reportsTheErrorAndKeepsTheWarning() {
        BackupDTO dto = backupDto();
        when(backupBO.get(7)).thenReturn(dto);
        when(backupBO.getJobState(dto)).thenReturn(BackupBO.JobState.FAILED);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(7);

        handler.progress(request, mock(ExtendedResponse.class));

        assertEquals(ActionResult.ERROR, handler.getMessage().getLevel());
        assertEquals(
                "administration.maintenance.backup.error.couldnt_create_backup",
                handler.getMessage().getText());
        verify(request, never()).setScopedSessionAttribute("system_warning_backup", false);
    }

    @Test
    void progress_whenTheJobCompleted_clearsTheWarning() {
        BackupDTO dto = backupDto();
        when(backupBO.get(7)).thenReturn(dto);
        when(backupBO.getJobState(dto)).thenReturn(BackupBO.JobState.COMPLETE);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(7);

        handler.progress(request, mock(ExtendedResponse.class));

        verify(request).setScopedSessionAttribute("system_warning_backup", false);
    }

    private static BackupDTO backupDto() {
        BackupDTO dto =
                new BackupDTO(
                        Map.of("single", Pair.of("Library", "Subtitle")),
                        BackupType.FULL,
                        BackupScope.SINGLE_SCHEMA);
        dto.setId(7);
        dto.setCurrentStep(0);
        dto.setSteps(3);
        return dto;
    }

    @ParameterizedTest
    @CsvSource({
        "gba, SINGLE_SCHEMA_FROM_MULTI_SCHEMA, gba",
        "single, SINGLE_SCHEMA, global;single",
        "global, MULTI_SCHEMA, global;gba;bckv"
    })
    @SuppressWarnings("unchecked")
    void prepare_leavesTheGlobalSchemaOutOfALibrarysBackupOnly(
            String schema, BackupScope scope, String expected) {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.getString(org.mockito.ArgumentMatchers.anyString())).thenReturn("t");
        handler.setConfigurationBO(configurationBO);
        handler.setSchemaBO(mock(SchemaBO.class));

        ArgumentCaptor<Map<String, Pair<String, String>>> schemas =
                ArgumentCaptor.forClass(Map.class);
        when(backupBO.getBackupScope(schema)).thenReturn(scope);
        when(backupBO.prepare(
                        schemas.capture(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(backupDto());

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getString("type")).thenReturn("full");
        when(request.getString("schemas")).thenReturn("gba,bckv");

        SchemaThreadLocal.withSchema(
                schema, () -> handler.prepare(request, mock(ExtendedResponse.class)));

        assertEquals(Set.of(expected.split(";")), schemas.getValue().keySet());
    }
}
