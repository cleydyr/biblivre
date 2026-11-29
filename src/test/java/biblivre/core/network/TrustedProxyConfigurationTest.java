package biblivre.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.core.utils.NetworkUtils;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.catalina.Globals;
import org.apache.catalina.filters.RemoteIpFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TrustedProxyConfigurationTest {

    private static final String NGINX_ON_SAME_HOST = "127.0.0.1";

    private static final String NGINX_CONTAINER = "172.30.57.10";

    private static final String INTERNET_CLIENT = "203.0.113.5";

    private static final String LAN_CLIENT = "192.168.1.10";

    @Test
    void spoofedHeaderFromAnUntrustedPeerIsIgnored() throws Exception {
        HttpServletRequest seen =
                filter(Map.of(), request(INTERNET_CLIENT, "X-Forwarded-For", "127.0.0.1"));

        assertEquals(INTERNET_CLIENT, seen.getRemoteAddr());
        assertFalse(NetworkUtils.isLocalRequest(seen));
    }

    @Test
    void lanClientCannotClaimLoopback() throws Exception {
        // Tomcat's own default would trust every private range and then take the leftmost entry.
        HttpServletRequest seen =
                filter(Map.of(), request(LAN_CLIENT, "X-Forwarded-For", "127.0.0.1"));

        assertEquals(LAN_CLIENT, seen.getRemoteAddr());
        assertFalse(NetworkUtils.isLocalRequest(seen));
    }

    @Test
    void addressAppendedByTrustedProxyBecomesTheClient() throws Exception {
        HttpServletRequest seen =
                filter(Map.of(), request(NGINX_ON_SAME_HOST, "X-Forwarded-For", INTERNET_CLIENT));

        assertEquals(INTERNET_CLIENT, seen.getRemoteAddr());
        assertEquals(INTERNET_CLIENT, NetworkUtils.remoteIpAddress(seen));
    }

    @Test
    void spoofedLeftmostEntryBehindAppendingProxyIsIgnored() throws Exception {
        HttpServletRequest seen =
                filter(
                        Map.of(),
                        request(
                                NGINX_ON_SAME_HOST,
                                "X-Forwarded-For",
                                "127.0.0.1, " + INTERNET_CLIENT));

        assertEquals(INTERNET_CLIENT, seen.getRemoteAddr());
        assertFalse(NetworkUtils.isLocalRequest(seen));
    }

    @Test
    void rightmostAddressThatIsNotATrustedProxyWins() throws Exception {
        Map<String, String> trustNginxContainer =
                Map.of("biblivre.proxy.trusted", "127.0.0.0/8," + NGINX_CONTAINER);

        HttpServletRequest seen =
                filter(
                        trustNginxContainer,
                        request(
                                NGINX_CONTAINER,
                                "X-Forwarded-For",
                                "10.9.9.9, " + INTERNET_CLIENT + ", 127.0.0.1"));

        assertEquals(INTERNET_CLIENT, seen.getRemoteAddr());
    }

    @Test
    void proxyOutsideTheTrustedListIsNotBelieved() throws Exception {
        HttpServletRequest seen =
                filter(Map.of(), request(NGINX_CONTAINER, "X-Forwarded-For", INTERNET_CLIENT));

        assertEquals(NGINX_CONTAINER, seen.getRemoteAddr());
    }

    @Test
    void emptyTrustedListIgnoresForwardingHeadersEvenFromLoopback() throws Exception {
        HttpServletRequest seen =
                filter(
                        Map.of("biblivre.proxy.trusted", ""),
                        request(NGINX_ON_SAME_HOST, "X-Forwarded-For", INTERNET_CLIENT));

        assertEquals(NGINX_ON_SAME_HOST, seen.getRemoteAddr());
    }

    @Test
    void forwardedProtoFromTrustedProxyMarksRequestSecure() throws Exception {
        MockHttpServletRequest request =
                request(NGINX_ON_SAME_HOST, "X-Forwarded-For", INTERNET_CLIENT);
        request.addHeader("X-Forwarded-Proto", "https");

        HttpServletRequest seen = filter(Map.of(), request);

        // Tomcat's own request answers isSecure() from this attribute; the mock does not.
        assertEquals(Boolean.TRUE, seen.getAttribute(Globals.REMOTE_IP_FILTER_SECURE));
        assertEquals("https", seen.getScheme());
        assertEquals(443, seen.getServerPort());
    }

    @Test
    void forwardedProtoFromUntrustedPeerIsIgnored() throws Exception {
        HttpServletRequest seen =
                filter(Map.of(), request(INTERNET_CLIENT, "X-Forwarded-Proto", "https"));

        assertNull(seen.getAttribute(Globals.REMOTE_IP_FILTER_SECURE));
        assertEquals("http", seen.getScheme());
    }

    @Test
    void invalidTrustedEntryFailsAtStartup() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                new TrustedProxyConfiguration()
                                        .remoteIpFilterRegistration(
                                                TrustedProxyPropertiesTest.bind(
                                                        Map.of(
                                                                "biblivre.proxy.trusted",
                                                                "nginx"))));

        assertTrue(error.getMessage().contains("biblivre.proxy.trusted"));
    }

    @Test
    void runsFirstAndAlsoOnErrorDispatches() {
        FilterRegistrationBean<RemoteIpFilter> registration =
                new TrustedProxyConfiguration()
                        .remoteIpFilterRegistration(TrustedProxyPropertiesTest.bind(Map.of()));

        assertEquals(Ordered.HIGHEST_PRECEDENCE, registration.getOrder());
        assertTrue(registration.determineDispatcherTypes().contains(DispatcherType.REQUEST));
        assertTrue(registration.determineDispatcherTypes().contains(DispatcherType.ERROR));
    }

    private static MockHttpServletRequest request(String peer, String header, String value) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.setRemoteAddr(peer);
        request.addHeader(header, value);
        return request;
    }

    private static HttpServletRequest filter(
            Map<String, String> properties, MockHttpServletRequest request) throws Exception {
        FilterRegistrationBean<RemoteIpFilter> registration =
                new TrustedProxyConfiguration()
                        .remoteIpFilterRegistration(TrustedProxyPropertiesTest.bind(properties));

        MockFilterConfig config = new MockFilterConfig("remoteIpFilter");
        registration.getInitParameters().forEach(config::addInitParameter);

        RemoteIpFilter filter = registration.getFilter();
        filter.init(config);

        AtomicReference<ServletRequest> seen = new AtomicReference<>();
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> seen.set(req));

        return (HttpServletRequest) seen.get();
    }
}
