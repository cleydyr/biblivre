package biblivre.login.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import biblivre.core.schemas.SchemaBO;
import biblivre.login.LoginBO;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** The verify endpoint must stay unmapped unless a real internal API key is configured. */
class LoginAuditVerifyControllerRegistrationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    // Registered as plain singletons so their @Autowired setters are not processed.
                    .withInitializer(
                            context -> {
                                var beanFactory = context.getBeanFactory();
                                beanFactory.registerSingleton("loginBO", mock(LoginBO.class));
                                beanFactory.registerSingleton("schemaBO", mock(SchemaBO.class));
                            })
                    .withUserConfiguration(LoginAuditVerifyController.class);

    @Test
    void notRegisteredByDefault() {
        contextRunner.run(
                context -> assertThat(context).doesNotHaveBean(LoginAuditVerifyController.class));
    }

    @Test
    void notRegisteredWhenEnabledWithoutKey() {
        contextRunner
                .withPropertyValues("login-audit.enabled=true")
                .run(
                        context ->
                                assertThat(context)
                                        .doesNotHaveBean(LoginAuditVerifyController.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "dev-internal-key"})
    void notRegisteredWithBlankOrLegacyDefaultKey(String key) {
        contextRunner
                .withPropertyValues("login-audit.enabled=true", "login-audit.api-key=" + key)
                .run(
                        context ->
                                assertThat(context)
                                        .doesNotHaveBean(LoginAuditVerifyController.class));
    }

    @Test
    void notRegisteredWhenLoginAuditIsDisabled() {
        contextRunner
                .withPropertyValues("login-audit.enabled=false", "login-audit.api-key=real-key")
                .run(
                        context ->
                                assertThat(context)
                                        .doesNotHaveBean(LoginAuditVerifyController.class));
    }

    @Test
    void registeredWhenEnabledWithRealKey() {
        contextRunner
                .withPropertyValues("login-audit.enabled=true", "login-audit.api-key=real-key")
                .run(
                        context -> {
                            assertThat(context).hasNotFailed();
                            assertThat(context).hasSingleBean(LoginAuditVerifyController.class);
                        });
    }

    @Test
    void applicationYmlHasNoFallbackKey() throws IOException {
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader()
                        .load("application", new ClassPathResource("application.yml"));

        StandardEnvironment environment = new StandardEnvironment();
        // Leave the real environment out so LOGIN_AUDIT_INTERNAL_API_KEY counts as unset.
        environment
                .getPropertySources()
                .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment
                .getPropertySources()
                .remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        sources.forEach(environment.getPropertySources()::addLast);

        assertThat(environment.getProperty(LoginAuditApiKey.PROPERTY)).isEmpty();
        assertThat(
                        LoginAuditApiKey.isConfigured(
                                environment.getProperty(LoginAuditApiKey.PROPERTY)))
                .isFalse();
    }
}
