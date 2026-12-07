package biblivre.core.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.administration.setup.State;
import biblivre.cataloging.TabFieldsBO;
import biblivre.circulation.user.UserFieldBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.RequestParserHelper;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.translations.TranslationBO;
import biblivre.core.translations.TranslationsMap;
import biblivre.core.utils.Constants;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.util.ReflectionTestUtils;

class SchemaServletTest {

    @AfterEach
    void tearDown() {
        SchemaThreadLocal.remove();
    }

    @Test
    void setRequestParserHelper_isAutowired() throws Exception {
        Method setter =
                SchemaServlet.class.getMethod("setRequestParserHelper", RequestParserHelper.class);

        assertNotNull(
                setter.getAnnotation(Autowired.class),
                "RequestParserHelper must be Spring-injected so extra/ static files can wrap the request");
    }

    @Test
    void service_forwardsApiRequestsToDispatcherServlet() throws Exception {
        RecordingRequestDispatcher requestDispatcher = new RecordingRequestDispatcher();
        SchemaServlet servlet = servletWithNamedDispatcher(requestDispatcher);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v2/schemas");
        request.setServletPath("/api/v2/schemas");
        MockHttpServletResponse response = new MockHttpServletResponse();

        servlet.service(request, response);

        assertSame(request, requestDispatcher.forwardedRequest);
        assertSame(response, requestDispatcher.forwardedResponse);
    }

    @Test
    void service_throwsWhenDispatcherServletIsMissing() throws Exception {
        SchemaServlet servlet = new SchemaServlet();
        servlet.init(new MockServletConfig(new MockServletContext()));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v2/schemas");
        request.setServletPath("/api/v2/schemas");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ServletException exception =
                assertThrows(ServletException.class, () -> servlet.service(request, response));

        assertTrue(exception.getMessage().contains("dispatcherServlet"));
    }

    @Test
    void service_rendersErrorPageInsteadOfRerunningTheFailedAction() throws Exception {
        SchemaThreadLocal.setSchema("mylibrary");
        JsonController jsonController = mock(JsonController.class);
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        SchemaServlet servlet = new SchemaServlet();
        servlet.setJsonController(jsonController);
        servlet.setConfigurationBO(configurationBO);
        servlet.init(new MockServletConfig(new MockServletContext()));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/error");
        request.setServletPath("/error");
        request.setDispatcherType(DispatcherType.FORWARD);
        request.setParameter("controller", "json");
        request.setParameter("module", "circulation.lending");
        request.setParameter("action", "lend");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/mylibrary/");
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, HttpServletResponse.SC_FORBIDDEN);
        MockHttpServletResponse response = new MockHttpServletResponse();

        servlet.service(request, response);

        assertEquals(SchemaServlet.ERROR_PAGE, response.getForwardedUrl());
        verifyNoInteractions(jsonController, configurationBO);
    }

    @Test
    void service_rendersErrorPageWhenTheLibraryIsUnknown() throws Exception {
        SchemaThreadLocal.remove();
        SchemaServlet servlet = new SchemaServlet();
        servlet.init(new MockServletConfig(new MockServletContext()));

        for (String method : List.of("GET", "HEAD", "POST", "DELETE")) {
            MockHttpServletRequest request = new MockHttpServletRequest(method, "/error");
            request.setServletPath("/error");
            request.setDispatcherType(DispatcherType.ERROR);
            request.setAttribute(
                    RequestDispatcher.ERROR_STATUS_CODE, HttpServletResponse.SC_FORBIDDEN);
            MockHttpServletResponse response = new MockHttpServletResponse();

            servlet.service(request, response);

            assertEquals(SchemaServlet.ERROR_PAGE, response.getForwardedUrl(), method);
        }
    }

    @Test
    void doGet_doesNotReadConfigurationWhenSchemaIsUnset() throws Exception {
        SchemaThreadLocal.remove();
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        SchemaServlet servlet = new SchemaServlet();
        servlet.setConfigurationBO(configurationBO);
        servlet.init(new MockServletConfig(new MockServletContext()));

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getServletPath()).thenReturn("/other");
        when(request.getController()).thenReturn("");
        when(request.getString(anyString())).thenReturn("");
        when(request.getBoolean(anyString())).thenReturn(false);
        ExtendedResponse response = mock(ExtendedResponse.class);

        servlet.doGet(request, response);

        verify(configurationBO, never()).getBoolean(anyString());
    }

    @Test
    void doPost_rejectsRequestWhenSchemaIsUnset() throws Exception {
        SchemaThreadLocal.remove();
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        SchemaServlet servlet = new SchemaServlet();
        servlet.setConfigurationBO(configurationBO);
        servlet.init(new MockServletConfig(new MockServletContext()));
        ExtendedRequest request = mock(ExtendedRequest.class);
        ExtendedResponse response = mock(ExtendedResponse.class);

        IllegalStateException exception =
                assertThrows(IllegalStateException.class, () -> servlet.doPost(request, response));

        assertTrue(exception.getMessage().contains("schema"));
        verify(configurationBO, never()).getBoolean(anyString());
    }

    @Test
    void doGet_readsNewLibraryConfigurationWhenSchemaIsSet() throws Exception {
        SchemaThreadLocal.setSchema("mylibrary");
        boolean wasLocked = State.LOCKED.get();
        State.LOCKED.set(false);
        try {
            ConfigurationBO configurationBO = mock(ConfigurationBO.class);
            when(configurationBO.getBoolean(Constants.CONFIG_NEW_LIBRARY)).thenReturn(false);
            SchemaServlet servlet = new SchemaServlet();
            servlet.setConfigurationBO(configurationBO);
            ReflectionTestUtils.setField(servlet, "logoHref", "https://biblivre.org.br");
            ReflectionTestUtils.setField(
                    servlet, "logoImageSrc", "/static/images/logo_biblivre.png");
            ReflectionTestUtils.setField(servlet, "logoImageAlt", "Biblivre");
            ReflectionTestUtils.setField(servlet, "footerHref", "https://biblivre.org.br");
            ReflectionTestUtils.setField(servlet, "footerText", "Biblivre");
            ReflectionTestUtils.setField(servlet, "footerPre", "Copyright");
            servlet.init(new MockServletConfig(new MockServletContext()));

            ExtendedRequest request = mock(ExtendedRequest.class);
            when(request.getServletPath()).thenReturn("/error");
            when(request.getController()).thenReturn("");
            when(request.getString(anyString())).thenReturn("");
            when(request.getBoolean(anyString())).thenReturn(false);
            ExtendedResponse response = mock(ExtendedResponse.class);

            servlet.doGet(request, response);

            verify(configurationBO).getBoolean(Constants.CONFIG_NEW_LIBRARY);
            verify(request).dispatch(eq("/WEB-INF/jsp/index.jsp"), eq(response));
        } finally {
            State.LOCKED.set(wasLocked);
        }
    }

    @Test
    void doGet_servesTranslationsOfTheRequestLibrary() throws Exception {
        SchemaThreadLocal.setSchema("mylibrary");
        TranslationBO translationBO = translationBOServing("mylibrary");
        SchemaServlet servlet = staticServlet(translationBO, mock(SchemaBO.class));
        MockHttpServletResponse response = new MockHttpServletResponse();

        servlet.doGet(staticRequest("mylibrary.pt-BR.123.i18n.js", null), response);

        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
        assertEquals("translations", response.getContentAsString());
        verify(translationBO).get("pt-BR");
    }

    @Test
    void doGet_servesTranslationsOfAnotherLoadedLibraryWhenNoLibraryIsBound() throws Exception {
        // Script URLs carry no library segment, so the request itself resolves to global.
        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);
        TranslationBO translationBO = translationBOServing("mylibrary");
        SchemaBO schemaBO = mock(SchemaBO.class);
        when(schemaBO.isLoaded("mylibrary")).thenReturn(true);
        SchemaServlet servlet = staticServlet(translationBO, schemaBO);
        MockHttpServletResponse response = new MockHttpServletResponse();

        servlet.doGet(staticRequest("mylibrary.pt-BR.123.i18n.js", null), response);

        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
        verify(translationBO).get("pt-BR");
    }

    @Test
    void doGet_returnsNotFoundForAnUnknownLibrary() throws Exception {
        SchemaThreadLocal.setSchema(Constants.GLOBAL_SCHEMA);
        TranslationBO translationBO = mock(TranslationBO.class);
        UserFieldBO userFieldBO = mock(UserFieldBO.class);
        TabFieldsBO tabFieldsBO = mock(TabFieldsBO.class);
        SchemaServlet servlet = staticServlet(translationBO, mock(SchemaBO.class));
        servlet.setUserFields(userFieldBO);
        servlet.setTabFieldsBO(tabFieldsBO);

        for (String fileName :
                List.of(
                        "missing.pt-BR.123.i18n.js",
                        "missing.circulation.123.user_fields.js",
                        "missing.cataloging.biblio.123.form.js")) {
            MockHttpServletResponse response = new MockHttpServletResponse();

            servlet.doGet(staticRequest(fileName, null), response);

            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.getStatus(), fileName);
        }
        verifyNoInteractions(translationBO, userFieldBO, tabFieldsBO);
        assertEquals(Constants.GLOBAL_SCHEMA, SchemaThreadLocal.get());
    }

    @Test
    void doGet_returnsNotFoundForAnotherLibraryOnABoundHost() throws Exception {
        SchemaThreadLocal.setSchema("mylibrary");
        TranslationBO translationBO = mock(TranslationBO.class);
        SchemaBO schemaBO = mock(SchemaBO.class);
        when(schemaBO.isLoaded("otherlibrary")).thenReturn(true);
        SchemaServlet servlet = staticServlet(translationBO, schemaBO);
        MockHttpServletResponse response = new MockHttpServletResponse();

        servlet.doGet(staticRequest("otherlibrary.pt-BR.123.i18n.js", "mylibrary"), response);

        assertEquals(HttpServletResponse.SC_NOT_FOUND, response.getStatus());
        verifyNoInteractions(translationBO);
    }

    @Test
    void doGet_returnsNotFoundForAMalformedFileName() throws Exception {
        SchemaThreadLocal.setSchema("mylibrary");
        TranslationBO translationBO = mock(TranslationBO.class);
        TabFieldsBO tabFieldsBO = mock(TabFieldsBO.class);
        SchemaServlet servlet = staticServlet(translationBO, mock(SchemaBO.class));
        servlet.setTabFieldsBO(tabFieldsBO);

        for (String fileName : List.of("mylibrary.i18n.js", "mylibrary.form.js")) {
            MockHttpServletResponse response = new MockHttpServletResponse();

            servlet.doGet(staticRequest(fileName, null), response);

            assertEquals(HttpServletResponse.SC_NOT_FOUND, response.getStatus(), fileName);
        }
        verifyNoInteractions(translationBO, tabFieldsBO);
    }

    private static TranslationBO translationBOServing(String schema) {
        TranslationsMap translationsMap = mock(TranslationsMap.class);
        when(translationsMap.toJavascriptString()).thenReturn("translations");
        TranslationBO translationBO = mock(TranslationBO.class);
        when(translationBO.get("pt-BR"))
                .thenAnswer(
                        invocation -> {
                            assertEquals(schema, SchemaThreadLocal.get());
                            return translationsMap;
                        });
        return translationBO;
    }

    private static SchemaServlet staticServlet(TranslationBO translationBO, SchemaBO schemaBO)
            throws Exception {
        SchemaServlet servlet = new SchemaServlet();
        servlet.setTranslationBO(translationBO);
        servlet.setSchemaBO(schemaBO);
        servlet.init(new MockServletConfig(new MockServletContext()));
        return servlet;
    }

    private static MockHttpServletRequest staticRequest(String fileName, String boundSchema) {
        String path = "/static/scripts/" + fileName;
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        if (boundSchema != null) {
            request.addHeader(SchemaUtil.BOUND_SCHEMA_HEADER, boundSchema);
        }
        return request;
    }

    private static SchemaServlet servletWithNamedDispatcher(RequestDispatcher requestDispatcher)
            throws Exception {
        MockServletContext servletContext = new MockServletContext();
        servletContext.registerNamedDispatcher("dispatcherServlet", requestDispatcher);

        SchemaServlet servlet = new SchemaServlet();
        servlet.init(new MockServletConfig(servletContext));
        return servlet;
    }

    private static final class RecordingRequestDispatcher implements RequestDispatcher {
        private ServletRequest forwardedRequest;
        private ServletResponse forwardedResponse;

        @Override
        public void forward(ServletRequest request, ServletResponse response) {
            this.forwardedRequest = request;
            this.forwardedResponse = response;
        }

        @Override
        public void include(ServletRequest request, ServletResponse response) {}
    }
}
