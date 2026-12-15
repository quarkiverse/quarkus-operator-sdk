package io.quarkiverse.operatorsdk.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import org.jboss.jandex.Index;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.Test;

import io.fabric8.kubernetes.api.model.HasMetadata;
import io.fabric8.kubernetes.api.model.ObjectMeta;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;

/**
 * Checks how the extension behaves when classes it needs to introspect are available on the classpath but are not part of
 * the Jandex index.
 */
class JandexIndexRequirementsTest {

    private static final Logger log = Logger.getLogger(JandexIndexRequirementsTest.class);

    @Test
    void reconcilerMissingFromIndexShouldBeSilentlyIgnored() throws IOException {
        // UnindexedReconciler is on the classpath but is not added to the index
        final var reconcilers = knownReconcilers(Reconciler.class, CustomResource.class, IndexedResource.class,
                IndexedReconciler.class);

        assertEquals(List.of(IndexedReconciler.class.getName()), reconcilers);
    }

    @Test
    void resourceMissingFromIndexShouldFail() {
        // IndexedResource is on the classpath but is not added to the index
        final var e = assertThrows(IllegalStateException.class,
                () -> knownReconcilers(Reconciler.class, CustomResource.class, IndexedReconciler.class));

        assertTrue(e.getMessage().contains("'" + IndexedResource.class.getName() + "' has not been found in the Jandex index"),
                e.getMessage());
    }

    @Test
    void resourceSuperclassMissingFromIndexShouldFail() {
        // BaseResource is on the classpath but is not added to the index
        final var e = assertThrows(IllegalStateException.class,
                () -> knownReconcilers(Reconciler.class, ChildResource.class, ChildResourceReconciler.class));

        assertTrue(e.getMessage().contains("The class " + BaseResource.class.getName() + " is not inside the Jandex index"),
                e.getMessage());
    }

    private static List<String> knownReconcilers(Class<?>... indexedClasses) throws IOException {
        final var context = ClassUtils.context(Index.of(indexedClasses), log, Set.of());
        return ClassUtils.getKnownReconcilers(context)
                .map(info -> info.classInfo().name().toString())
                .toList();
    }

    @Group("example.com")
    @Version("v1")
    static class IndexedResource extends CustomResource<Void, Void> {
    }

    static class IndexedReconciler implements Reconciler<IndexedResource> {

        @Override
        public UpdateControl<IndexedResource> reconcile(IndexedResource resource, Context<IndexedResource> context) {
            return UpdateControl.noUpdate();
        }
    }

    static class UnindexedReconciler implements Reconciler<IndexedResource> {

        @Override
        public UpdateControl<IndexedResource> reconcile(IndexedResource resource, Context<IndexedResource> context) {
            return UpdateControl.noUpdate();
        }
    }

    static class BaseResource implements HasMetadata {

        @Override
        public ObjectMeta getMetadata() {
            return null;
        }

        @Override
        public void setMetadata(ObjectMeta metadata) {
        }

        @Override
        public void setApiVersion(String version) {
        }
    }

    @Group("example.com")
    @Version("v1")
    static class ChildResource extends BaseResource {
    }

    static class ChildResourceReconciler implements Reconciler<ChildResource> {

        @Override
        public UpdateControl<ChildResource> reconcile(ChildResource resource, Context<ChildResource> context) {
            return UpdateControl.noUpdate();
        }
    }
}
