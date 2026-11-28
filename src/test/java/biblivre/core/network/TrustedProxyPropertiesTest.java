package biblivre.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class TrustedProxyPropertiesTest {

    static TrustedProxyProperties bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("biblivre.proxy", TrustedProxyProperties.class);
    }

    @Test
    void defaultsToLoopbackOnly() {
        TrustedProxyProperties properties = bind(Map.of());

        assertEquals("127.0.0.0/8,::1/128", properties.asCidrList());
    }

    @Test
    void bindsCommaSeparatedValueAndTurnsBareAddressesIntoSingleHostBlocks() {
        TrustedProxyProperties properties =
                bind(Map.of("biblivre.proxy.trusted", "10.0.4.17, 172.30.57.0/24 ,fd00::5"));

        assertEquals("10.0.4.17/32,172.30.57.0/24,fd00::5/128", properties.asCidrList());
    }

    @Test
    void emptyValueTrustsNoProxy() {
        TrustedProxyProperties properties = bind(Map.of("biblivre.proxy.trusted", ""));

        assertEquals("", properties.asCidrList());
    }
}
