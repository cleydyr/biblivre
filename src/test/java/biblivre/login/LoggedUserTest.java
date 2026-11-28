package biblivre.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.core.SchemaThreadLocal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

class LoggedUserTest {

    @AfterEach
    void clearSchema() {
        SchemaThreadLocal.remove();
    }

    static LoginDTO login(int id) {
        LoginDTO login = new LoginDTO();
        login.setId(id);
        return login;
    }

    @Test
    void attributeNameIsScopedBySchema() {
        assertEquals("bib1.logged_user", LoggedUser.attributeName("bib1"));
    }

    @Test
    void findsTheUserLoggedInToTheSchema() {
        MockHttpSession session = new MockHttpSession();
        LoginDTO user = login(7);
        session.setAttribute(LoggedUser.attributeName("bib1"), user);

        assertSame(user, LoggedUser.find(session, "bib1").orElseThrow());
    }

    @Test
    void doesNotSeeAUserLoggedInToAnotherSchema() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoggedUser.attributeName("bib1"), login(7));

        assertTrue(LoggedUser.find(session, "bib2").isEmpty());
    }

    @Test
    void isEmptyWithoutSessionSchemaOrLoginDto() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoggedUser.attributeName("bib1"), "not a LoginDTO");

        assertTrue(LoggedUser.find(null, "bib1").isEmpty());
        assertTrue(LoggedUser.find(session, null).isEmpty());
        assertTrue(LoggedUser.find(session, "bib1").isEmpty());
    }

    @Test
    void findByRequestUsesCurrentSchemaWithoutCreatingASession() {
        SchemaThreadLocal.setSchema("bib1");
        MockHttpServletRequest anonymous = new MockHttpServletRequest();

        assertTrue(LoggedUser.find(anonymous).isEmpty());
        assertNull(anonymous.getSession(false));

        MockHttpServletRequest loggedIn = new MockHttpServletRequest();
        LoginDTO user = login(42);
        loggedIn.getSession().setAttribute(LoggedUser.attributeName("bib1"), user);

        assertSame(user, LoggedUser.find(loggedIn).orElseThrow());
    }
}
