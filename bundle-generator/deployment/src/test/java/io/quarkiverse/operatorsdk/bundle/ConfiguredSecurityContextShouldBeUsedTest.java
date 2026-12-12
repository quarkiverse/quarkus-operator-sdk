package io.quarkiverse.operatorsdk.bundle;

import static io.quarkiverse.operatorsdk.bundle.Utils.BUNDLE;
import static io.quarkiverse.operatorsdk.bundle.Utils.getCSVFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.operatorsdk.bundle.sources.First;
import io.quarkiverse.operatorsdk.bundle.sources.ReconcilerWithNoCsvMetadata;
import io.quarkus.test.ProdBuildResults;
import io.quarkus.test.ProdModeTestResults;
import io.quarkus.test.QuarkusProdModeTest;

public class ConfiguredSecurityContextShouldBeUsedTest {

    public static final String APPLICATION_NAME = "configured-security-context";
    public static final long RUN_AS_USER = 1001L;
    @RegisterExtension
    static final QuarkusProdModeTest config = new QuarkusProdModeTest()
            .setApplicationName(APPLICATION_NAME)
            .withApplicationRoot((jar) -> jar
                    .addClasses(First.class, ReconcilerWithNoCsvMetadata.class))
            .overrideConfigKey("quarkus.kubernetes.security-context.run-as-non-root", "true")
            .overrideConfigKey("quarkus.kubernetes.security-context.run-as-user", String.valueOf(RUN_AS_USER))
            .overrideConfigKey("quarkus.kubernetes.security-context.read-only-root-filesystem", "true")
            .overrideConfigKey("quarkus.kubernetes.security-context.allow-privilege-escalation", "false");

    @ProdBuildResults
    private ProdModeTestResults prodModeTestResults;

    @Test
    public void shouldPropagateSecurityContextToCsvDeployment() throws IOException {
        final var bundle = prodModeTestResults.getBuildDir().resolve(BUNDLE);
        assertTrue(Files.exists(bundle.resolve(APPLICATION_NAME)));
        final var csv = getCSVFor(bundle, APPLICATION_NAME);
        final var deployment = csv.getSpec().getInstall().getSpec().getDeployments().get(0);
        assertEquals(APPLICATION_NAME, deployment.getName());

        final var podSpec = deployment.getSpec().getTemplate().getSpec();
        final var podSecurityContext = podSpec.getSecurityContext();
        assertNotNull(podSecurityContext);
        assertEquals(true, podSecurityContext.getRunAsNonRoot());
        assertEquals(RUN_AS_USER, podSecurityContext.getRunAsUser());

        final var containerSecurityContext = podSpec.getContainers().get(0).getSecurityContext();
        assertNotNull(containerSecurityContext);
        assertEquals(true, containerSecurityContext.getReadOnlyRootFilesystem());
        assertEquals(false, containerSecurityContext.getAllowPrivilegeEscalation());
    }

}
