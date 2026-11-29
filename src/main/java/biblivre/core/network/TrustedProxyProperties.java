package biblivre.core.network;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Reverse proxies whose {@code X-Forwarded-For} / {@code X-Forwarded-Proto} headers Biblivre
 * believes.
 *
 * <p>A request's client address is only taken from {@code X-Forwarded-For} when the TCP peer is one
 * of these proxies, and the header is then read right to left, skipping further trusted proxies, so
 * a value a client puts in the header itself is ignored. Every proxy listed here must therefore
 * <em>append</em> the address it received the request from to {@code X-Forwarded-For} (nginx:
 * {@code proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;}).
 *
 * <p>Entries are IP addresses or CIDR blocks. Do not list a range that ordinary clients connect
 * from: such a client could then name any address it likes. Override with env {@code
 * BIBLIVRE_PROXY_TRUSTED} (comma separated); set it to an empty value to ignore forwarding headers
 * altogether.
 *
 * @param trusted addresses or CIDR blocks of the proxies in front of Biblivre
 */
@ConfigurationProperties(prefix = "biblivre.proxy")
public record TrustedProxyProperties(
        @DefaultValue({"127.0.0.0/8", "::1/128"}) List<String> trusted) {

    public TrustedProxyProperties {
        trusted = trusted == null ? List.of() : List.copyOf(trusted);
    }

    /**
     * The trusted proxies as the comma separated CIDR list {@link
     * org.apache.catalina.filters.RemoteIpFilter} expects. A bare address becomes a single-host
     * block, since Tomcat reads a value without any {@code /} as a regular expression.
     */
    String asCidrList() {
        return trusted.stream()
                .map(String::trim)
                .filter(entry -> !entry.isEmpty())
                .map(TrustedProxyProperties::toCidr)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private static String toCidr(String entry) {
        if (entry.contains("/")) {
            return entry;
        }

        return entry.contains(":") ? entry + "/128" : entry + "/32";
    }
}
