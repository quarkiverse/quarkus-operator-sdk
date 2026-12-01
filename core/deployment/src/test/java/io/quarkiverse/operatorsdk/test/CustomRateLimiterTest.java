package io.quarkiverse.operatorsdk.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.javaoperatorsdk.operator.api.config.ConfigurationService;
import io.quarkiverse.operatorsdk.test.sources.CustomRateLimiter;
import io.quarkiverse.operatorsdk.test.sources.CustomRateLimiterReconciler;
import io.quarkus.test.QuarkusExtensionTest;

public class CustomRateLimiterTest {

    @RegisterExtension
    static QuarkusExtensionTest runner = new QuarkusExtensionTest()
            .overrideConfigKey("quarkus.operator-sdk.start-operator", "false")
            .withApplicationRoot(
                    jar -> jar.addClasses(CustomRateLimiterReconciler.class, CustomRateLimiter.class));

    @Inject
    ConfigurationService configurationService;

    @Inject
    CustomRateLimiterReconciler testReconciler;

    @Test
    void customRateLimiterClassShouldBeUsed() {
        final var config = configurationService.getConfigurationFor(testReconciler);
        assertEquals(CustomRateLimiter.class, config.getRateLimiter().getClass());
    }
}
