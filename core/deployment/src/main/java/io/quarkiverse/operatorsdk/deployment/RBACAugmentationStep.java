package io.quarkiverse.operatorsdk.deployment;

import java.util.List;
import java.util.function.BooleanSupplier;

import io.fabric8.kubernetes.api.model.rbac.ClusterRole;
import io.fabric8.kubernetes.api.model.rbac.ClusterRoleBinding;
import io.fabric8.kubernetes.api.model.rbac.RoleBinding;
import io.quarkiverse.operatorsdk.runtime.BuildTimeOperatorConfiguration;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Produce;
import io.quarkus.deployment.builditem.ApplicationInfoBuildItem;
import io.quarkus.deployment.pkg.builditem.ArtifactResultBuildItem;
import io.quarkus.kubernetes.deployment.Constants;
import io.quarkus.kubernetes.deployment.KubernetesConfig;
import io.quarkus.kubernetes.deployment.ResourceNameUtil;
import io.quarkus.kubernetes.spi.KubernetesClusterRoleBindingBuildItem;
import io.quarkus.kubernetes.spi.KubernetesClusterRoleBuildItem;
import io.quarkus.kubernetes.spi.KubernetesEffectiveServiceAccountBuildItem;
import io.quarkus.kubernetes.spi.KubernetesRoleBindingBuildItem;
import io.quarkus.kubernetes.spi.PolicyRule;
import io.quarkus.kubernetes.spi.RoleRef;
import io.quarkus.kubernetes.spi.Subject;
import io.quarkus.kubernetes.spi.Targetable;

public class RBACAugmentationStep {
    private static final String ANY_TARGET = null;

    private static class IsRBACEnabled implements BooleanSupplier {

        private BuildTimeOperatorConfiguration config;

        @Override
        public boolean getAsBoolean() {
            return !config.disableRbacGeneration();
        }
    }

    /**
     * Resolves the operator's ServiceAccount from the effective ServiceAccount computed by the Quarkus Kubernetes extension,
     * falling back to the name (and namespace) of the application's Kubernetes resources if none is available. This is not
     * conditioned on RBAC generation being enabled since other extensions (e.g. Helm) also need this information.
     */
    @BuildStep
    OperatorServiceAccountBuildItem resolveOperatorServiceAccount(KubernetesConfig kubernetesConfig,
            ApplicationInfoBuildItem applicationInfo,
            List<KubernetesEffectiveServiceAccountBuildItem> effectiveServiceAccounts) {
        final var potentialSAs = Targetable.filteredByTarget(effectiveServiceAccounts, Constants.KUBERNETES).toList();
        if (potentialSAs.isEmpty()) {
            return new OperatorServiceAccountBuildItem(ResourceNameUtil.getResourceName(kubernetesConfig, applicationInfo),
                    kubernetesConfig.namespace().orElse(null));
        }
        if (potentialSAs.size() > 1) {
            throw new IllegalStateException(
                    "More than one effective service account found for application " + applicationInfo.getName());
        }
        final var serviceAccount = potentialSAs.get(0);
        return new OperatorServiceAccountBuildItem(serviceAccount.getServiceAccountName(), serviceAccount.getNamespace());
    }

    @BuildStep(onlyIf = IsRBACEnabled.class)
    @Produce(ArtifactResultBuildItem.class)
    void augmentRBACForResources(BuildTimeOperatorConfiguration buildTimeConfiguration,
            ControllerConfigurationsBuildItem configurations,
            OperatorServiceAccountBuildItem serviceAccount,
            BuildProducer<KubernetesClusterRoleBuildItem> clusterRolesProducer,
            BuildProducer<KubernetesRoleBindingBuildItem> roleBindingsProducer,
            BuildProducer<KubernetesClusterRoleBindingBuildItem> clusterRoleBindingsProducer) {

        final var configs = configurations.getControllerConfigs().values();
        ClusterRoles.createClusterRoles(configs, buildTimeConfiguration.crd().validate())
                .forEach(clusterRole -> clusterRolesProducer.produce(clusterRoleBuildItemFrom(clusterRole)));

        final String serviceAccountName = serviceAccount.getName();
        final String serviceAccountNamespace = serviceAccount.getNamespace();
        RoleBindings
                .createRoleBindings(configs, buildTimeConfiguration, serviceAccountName, serviceAccountNamespace)
                .forEach(binding -> roleBindingsProducer.produce(roleBindingItemFor(binding)));
        RoleBindings
                .createClusterRoleBindings(configs, buildTimeConfiguration, serviceAccountName, serviceAccountNamespace)
                .forEach(binding -> clusterRoleBindingsProducer.produce(clusterRoleBindingFor(binding)));
    }

    private KubernetesRoleBindingBuildItem roleBindingItemFor(RoleBinding binding) {
        final var roleRef = convertToQuarkusRoleRef(binding.getRoleRef());
        final var subjects = binding.getSubjects().stream()
                .map(RBACAugmentationStep::convertToQuarkusSubject)
                .toArray(Subject[]::new);

        return new KubernetesRoleBindingBuildItem(binding.getMetadata().getName(), binding.getMetadata().getNamespace(),
                RBACAugmentationStep.ANY_TARGET,
                binding.getMetadata().getLabels(), roleRef, subjects);
    }

    private KubernetesClusterRoleBindingBuildItem clusterRoleBindingFor(ClusterRoleBinding binding) {
        final var roleRef = convertToQuarkusRoleRef(binding.getRoleRef());
        final var subjects = binding.getSubjects().stream()
                .map(RBACAugmentationStep::convertToQuarkusSubject)
                .toArray(Subject[]::new);

        return new KubernetesClusterRoleBindingBuildItem(binding.getMetadata().getName(), RBACAugmentationStep.ANY_TARGET,
                binding.getMetadata().getLabels(), roleRef, subjects);
    }

    private static Subject convertToQuarkusSubject(io.fabric8.kubernetes.api.model.rbac.Subject subject) {
        return new Subject(subject.getApiGroup(), subject.getKind(), subject.getName(), subject.getNamespace());
    }

    private static RoleRef convertToQuarkusRoleRef(io.fabric8.kubernetes.api.model.rbac.RoleRef roleRef) {
        return new RoleRef(roleRef.getName(), RoleBindings.CLUSTER_ROLE.equals(roleRef.getKind()));
    }

    private static KubernetesClusterRoleBuildItem clusterRoleBuildItemFrom(ClusterRole clusterRole) {
        return new KubernetesClusterRoleBuildItem(clusterRole.getMetadata().getName(),
                clusterRole.getRules().stream().map(RBACAugmentationStep::convertToQuarkusPolicyRule).toList(), ANY_TARGET);
    }

    private static PolicyRule convertToQuarkusPolicyRule(io.fabric8.kubernetes.api.model.rbac.PolicyRule pr) {
        return new PolicyRule(pr.getApiGroups(), pr.getNonResourceURLs(), pr.getResourceNames(), pr.getResources(),
                pr.getVerbs());
    }
}
