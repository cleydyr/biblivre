package biblivre.core.network;

import jakarta.servlet.DispatcherType;
import org.apache.catalina.filters.RemoteIpFilter;
import org.apache.catalina.util.NetMaskSet;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Makes {@code request.getRemoteAddr()}, {@code getScheme()} and {@code isSecure()} reflect the
 * real client when Biblivre runs behind a reverse proxy.
 *
 * <p>Biblivre is usually deployed as a WAR in an external Tomcat, where Spring Boot's {@code
 * server.forward-headers-strategy} has no effect, so Tomcat's {@link RemoteIpFilter} is registered
 * as the first filter of the application instead. It only honours forwarding headers sent by a peer
 * in {@link TrustedProxyProperties#trusted()}.
 */
@Configuration
@EnableConfigurationProperties(TrustedProxyProperties.class)
public class TrustedProxyConfiguration {

    static final String INTERNAL_PROXIES = "internalProxies";

    static final String TRUSTED_PROXIES = "trustedProxies";

    static final String PORT_HEADER = "portHeader";

    @Bean
    public FilterRegistrationBean<RemoteIpFilter> remoteIpFilterRegistration(
            TrustedProxyProperties properties) {
        String internalProxies = properties.asCidrList();

        if (!internalProxies.isEmpty()) {
            try {
                NetMaskSet.parse(internalProxies);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Invalid biblivre.proxy.trusted (expected IP addresses or CIDR blocks): "
                                + e.getMessage(),
                        e);
            }
        }

        FilterRegistrationBean<RemoteIpFilter> registration =
                new FilterRegistrationBean<>(new RemoteIpFilter());

        // Always set, even when empty: without it Tomcat falls back to its built-in list, which
        // trusts every private range and so lets LAN clients forge their address.
        registration.addInitParameter(INTERNAL_PROXIES, internalProxies);
        registration.addInitParameter(TRUSTED_PROXIES, "");
        registration.addInitParameter(PORT_HEADER, "X-Forwarded-Port");
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        // ERROR is needed because Tomcat dispatches web.xml error pages with the unwrapped
        // request; error_fatal.jsp decides from the client address whether to print stack traces.
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);

        return registration;
    }
}
