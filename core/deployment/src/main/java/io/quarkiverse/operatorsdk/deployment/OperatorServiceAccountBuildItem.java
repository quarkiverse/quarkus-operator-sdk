package io.quarkiverse.operatorsdk.deployment;

import io.quarkus.builder.item.SimpleBuildItem;

/**
 * The ServiceAccount the operator runs with, as resolved by the Quarkus Kubernetes extension for the {@code kubernetes}
 * deployment target. This is the ServiceAccount the generated bindings must reference as their subject, regardless of how the
 * manifests are packaged (plain Kubernetes manifests, Helm chart...).
 */
public final class OperatorServiceAccountBuildItem extends SimpleBuildItem {
    private final String name;
    private final String namespace;

    public OperatorServiceAccountBuildItem(String name, String namespace) {
        this.name = name;
        this.namespace = namespace;
    }

    /**
     * @return the name of the operator's ServiceAccount
     */
    public String getName() {
        return name;
    }

    /**
     * @return the namespace of the operator's ServiceAccount, {@code null} if none was explicitly configured
     */
    public String getNamespace() {
        return namespace;
    }
}
