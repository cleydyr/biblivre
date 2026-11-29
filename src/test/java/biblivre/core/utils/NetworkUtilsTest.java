package biblivre.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class NetworkUtilsTest {

    @Test
    void loopbackPeersAreLocal() {
        assertTrue(NetworkUtils.isLocalRequest(from("127.0.0.1")));
        assertTrue(NetworkUtils.isLocalRequest(from("0:0:0:0:0:0:0:1")));
    }

    @Test
    void remotePeerIsNotLocal() {
        assertFalse(NetworkUtils.isLocalRequest(from("203.0.113.5")));
    }

    @Test
    void forwardedForHeaderIsNotReadDirectly() {
        MockHttpServletRequest request = from("203.0.113.5");
        request.addHeader("X-Forwarded-For", "127.0.0.1");

        assertFalse(NetworkUtils.isLocalRequest(request));
        assertEquals("203.0.113.5", NetworkUtils.remoteIpAddress(request));
    }

    @Test
    void nonLiteralAddressIsNotLocalAndIsNotResolved() {
        assertFalse(NetworkUtils.isLocalRequest(from("localhost")));
        assertFalse(NetworkUtils.isLocalRequest(from(null)));
    }

    private static MockHttpServletRequest from(String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        return request;
    }
}
