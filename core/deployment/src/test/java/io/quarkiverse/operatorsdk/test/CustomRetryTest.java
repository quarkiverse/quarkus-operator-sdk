package io.quarkiverse.operatorsdk.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.javaoperatorsdk.operator.api.config.ConfigurationService;
import io.quarkiverse.operatorsdk.test.sources.CustomRetry;
import io.quarkiverse.operatorsdk.test.sources.CustomRetryReconciler;
import io.quarkus.test.QuarkusExtensionTest;

public class CustomRetryTest {

    @RegisterExtension
    static QuarkusExtensionTest runner = new QuarkusExtensionTest()
            .overrideConfigKey("quarkus.operator-sdk.start-operator", "false")
            .withApplicationRoot(
                    jar -> jar.addClasses(CustomRetryReconciler.class, CustomRetry.class));

    @Inject
    ConfigurationService configurationService;

    @Inject
    CustomRetryReconciler testReconciler;

    @Test
    void customRetryClassShouldBeUsed() {
        final var config = configurationService.getConfigurationFor(testReconciler);
        assertEquals(CustomRetry.class, config.getRetry().getClass());
    }
}
