package biblivre.cataloging.search.intelligent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class IntelligentSearchServiceRegistrationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withBean(IntelligentSearchProperties.class)
                    // Plain singletons: mocks registered via withBean would still get their
                    // inherited @Autowired setters (e.g. AbstractDAO#setDataSource) processed.
                    .withInitializer(
                            context -> {
                                var beanFactory = context.getBeanFactory();
                                beanFactory.registerSingleton(
                                        "embeddingProvider", mock(EmbeddingProvider.class));
                                beanFactory.registerSingleton(
                                        "bibliographicSearchTextBuilder",
                                        mock(BibliographicSearchTextBuilder.class));
                                beanFactory.registerSingleton(
                                        "intelligentSearchDAO", mock(IntelligentSearchDAO.class));
                            })
                    .withBean(IntelligentSearchServiceImpl.class);

    @Test
    void serviceIsAbsentWhenIntelligentSearchIsDisabled() {
        contextRunner
                .withPropertyValues("biblivre.search.intelligent.enabled=false")
                .run(
                        context ->
                                assertThat(context)
                                        .doesNotHaveBean(IntelligentSearchService.class));
    }

    @Test
    void serviceIsAbsentWhenPropertyIsMissing() {
        contextRunner.run(
                context -> assertThat(context).doesNotHaveBean(IntelligentSearchService.class));
    }

    @Test
    void serviceIsRegisteredWhenIntelligentSearchIsEnabled() {
        contextRunner
                .withPropertyValues("biblivre.search.intelligent.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(IntelligentSearchService.class));
    }
}
