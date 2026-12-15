package io.quarkiverse.operatorsdk.helm.deployment.test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.operatorsdk.helm.deployment.test.sources.SimpleCR;
import io.quarkiverse.operatorsdk.helm.deployment.test.sources.SimpleReconciler;
import io.quarkiverse.operatorsdk.helm.deployment.test.sources.SimpleSpec;
import io.quarkiverse.operatorsdk.helm.deployment.test.sources.SimpleStatus;
import io.quarkus.test.ProdBuildResults;
import io.quarkus.test.ProdModeTestResults;
import io.quarkus.test.QuarkusProdModeTest;

/**
 * Checks that the bindings of the generated chart target the operator's ServiceAccount and not a ServiceAccount named after
 * the chart, when both names differ (#1442).
 */
class HelmCustomChartNameTest {

    private static final String APP_NAME = "helm-chart-test";
    private static final String CHART_NAME = "helm-chart-test-custom-chart";
    private static final String SERVICE_ACCOUNT_SUBJECT = "  - kind: ServiceAccount\n    name: " + APP_NAME + "\n";

    @RegisterExtension
    static final QuarkusProdModeTest config = new QuarkusProdModeTest()
            .setApplicationName(APP_NAME)
            .withApplicationRoot(
                    (jar) -> jar.addClasses(SimpleReconciler.class, SimpleCR.class, SimpleSpec.class, SimpleStatus.class))
            .overrideConfigKey("quarkus.helm.name", CHART_NAME);

    @ProdBuildResults
    private ProdModeTestResults prodModeTestResults;

    @Test
    void bindingsTargetOperatorServiceAccount() throws IOException {
        final var templatesDir = templatesDir();

        // sanity check: the chart's ServiceAccount is named after the application, not the chart
        assertThat(Files.readString(templatesDir.resolve("deployment.yaml")),
                containsString("serviceAccountName: " + APP_NAME + "\n"));

        final var crdRoleBinding = Files.readString(templatesDir.resolve("simple-crd-role-binding.yaml"));
        assertThat(crdRoleBinding, containsString(SERVICE_ACCOUNT_SUBJECT));
        assertThat(crdRoleBinding, not(containsString("\n    name: {{ $.Chart.Name }}")));

        final var validatingBinding = Files.readString(templatesDir.resolve("validating-clusterrolebinding.yaml"));
        assertThat(validatingBinding, containsString(SERVICE_ACCOUNT_SUBJECT));
        assertThat(validatingBinding, not(containsString("\n    name: {{ .Chart.Name }}")));
    }

    @Test
    void helmExpressionsArePreserved() throws IOException {
        final var templatesDir = templatesDir();

        final var crdRoleBinding = Files.readString(templatesDir.resolve("simple-crd-role-binding.yaml"));
        assertThat(crdRoleBinding, containsString("namespace: {{ $.Release.Namespace }}"));
        assertThat(crdRoleBinding, containsString("app.kubernetes.io/name: {{ .Chart.Name }}"));

        final var validatingBinding = Files.readString(templatesDir.resolve("validating-clusterrolebinding.yaml"));
        assertThat(validatingBinding, containsString("name: {{ .Chart.Name }}-crd-validating-role-binding"));
        assertThat(validatingBinding, containsString(
                "app.kubernetes.io/version: {{ .Chart.Version | replace \"+\" \"_\" | trunc 63 | trimSuffix \"-\" }}"));
        assertThat(validatingBinding, containsString("namespace: {{ .Release.Namespace }}"));
    }

    private Path templatesDir() {
        return prodModeTestResults.getBuildDir().resolve("helm")
                .resolve("kubernetes")
                .resolve(CHART_NAME)
                .resolve("templates");
    }
}
