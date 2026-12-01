package biblivre.administration.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.administration.backup.BackupScope;
import biblivre.administration.backup.BackupType;
import biblivre.administration.backup.RestoreBO;
import biblivre.administration.backup.RestoreOperation;
import biblivre.administration.backup.exception.RestoreException;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import java.io.File;
import java.util.List;
import org.json.JSONArray;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SetupHandlerTest {

    private Handler handler;
    private RestoreBO restoreBO;

    @BeforeEach
    void setUp() {
        restoreBO = mock(RestoreBO.class);
        handler = new Handler();
        handler.setRestoreBO(restoreBO);

        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());
    }

    @AfterEach
    void tearDown() {
        HandlerContextThreadLocal.remove();
    }

    @Test
    void listRestores_returnsEveryBackupAsAnArray() throws Exception {
        when(restoreBO.list())
                .thenReturn(
                        List.of(restoreOperation("newest.b5bz"), restoreOperation("older.b5bz")));

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        JSONArray restores = handler.getJson().getJSONArray("restores");
        assertEquals(2, restores.length());
        assertEquals("newest.b5bz", restores.getJSONObject(0).getString("file"));
        assertEquals("older.b5bz", restores.getJSONObject(1).getString("file"));
    }

    @Test
    void listRestores_whenNoBackupsExist_omitsRestores() throws Exception {
        when(restoreBO.list()).thenReturn(List.of());

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertTrue(handler.getJson().getBoolean("success"));
        assertFalse(handler.getJson().has("restores"));
    }

    @Test
    void listRestores_whenListingFails_reportsFailure() throws Exception {
        when(restoreBO.list()).thenThrow(new RestoreException("unreadable backup folder"));

        handler.listRestores(mock(ExtendedRequest.class), mock(ExtendedResponse.class));

        assertFalse(handler.getJson().getBoolean("success"));
        assertFalse(handler.getJson().has("restores"));
    }

    private static RestoreOperation restoreOperation(String fileName) {
        RestoreOperation restoreOperation = new RestoreOperation();
        restoreOperation.setValid(true);
        restoreOperation.setType(BackupType.FULL);
        restoreOperation.setBackupScope(BackupScope.SINGLE_SCHEMA);
        restoreOperation.setBackup(new File(fileName));
        return restoreOperation;
    }
}
