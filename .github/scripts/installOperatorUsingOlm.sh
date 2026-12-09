#!/usr/bin/env bash
NAME="${1}"
OPERATOR_LOCATION="${2}"
KIND_REGISTRY="${3-localhost:5000}"
K8S_NAMESPACE=operators
REGISTRY_NAMESPACE=$NAME
BUNDLE_IMAGE=$KIND_REGISTRY/$REGISTRY_NAMESPACE/$NAME-manifest-bundle:latest
CATALOG_IMAGE=$KIND_REGISTRY/$REGISTRY_NAMESPACE/$NAME-manifest-catalog:latest
CURRENT_PWD=$(pwd)

# Create and set namespace
kubectl config set-context --current --namespace=$K8S_NAMESPACE

# Build manifests and images
cd "$OPERATOR_LOCATION" || exit
"$CURRENT_PWD"/mvnw clean package -Dquarkus.container-image.build=true \
  -Dquarkus.container-image.push=true \
  -Dquarkus.container-image.insecure=true \
  -Dquarkus.container-image.registry="$KIND_REGISTRY" \
  -Dquarkus.container-image.group="$REGISTRY_NAMESPACE" \
  -Dquarkus.kubernetes.namespace=$K8S_NAMESPACE

copy_image_to_registry() {
  # create image and push it to the insecure internal registry, using skopeo since it seems it's not possible to do it directly using docker only
  docker save "$1" | skopeo copy --insecure-policy --dest-tls-verify=false docker-archive:/dev/stdin docker://"$1"
}

# Build Operator Bundle
bundle_name="$NAME"-operator
catalog_name="$NAME"-catalog
docker build -t "$BUNDLE_IMAGE" -f target/bundle/"$bundle_name"/bundle.Dockerfile target/bundle/"$bundle_name"
copy_image_to_registry "$BUNDLE_IMAGE"

# Build Catalog image as a file-based catalog (FBC), SQLite-based catalogs (`opm index add`) being deprecated
# See https://olm.operatorframework.io/docs/tasks/creating-a-catalog/
channel=alpha
catalog_build_dir=target/catalog-build
catalog_dir="$catalog_build_dir"/catalog
rm -rf "$catalog_build_dir"
mkdir -p "$catalog_dir"

# Render the bundle image as an olm.bundle blob, from which we extract the package and CSV names
if ! bundle_blob=$(opm render "$BUNDLE_IMAGE" --use-http --output json); then
  echo "Couldn't render bundle image $BUNDLE_IMAGE"
  exit 1
fi
package_name=$(echo "$bundle_blob" | jq -r '.package')
csv_name=$(echo "$bundle_blob" | jq -r '.name')

# The catalog is made of the package, its bundle(s) and the channel(s) linking them
{
  opm init "$package_name" --default-channel="$channel" --output json
  echo "$bundle_blob"
  jq -n --arg package "$package_name" --arg channel "$channel" --arg csv "$csv_name" \
    '{schema: "olm.channel", package: $package, name: $channel, entries: [{name: $csv}]}'
} > "$catalog_dir"/catalog.json

if ! opm validate "$catalog_dir"; then
  echo "Invalid catalog at $catalog_dir"
  exit 1
fi

cat <<EOF > "$catalog_build_dir"/catalog.Dockerfile
FROM quay.io/operator-framework/opm:latest
ENTRYPOINT ["/bin/opm"]
CMD ["serve", "/configs", "--cache-dir=/tmp/cache"]
ADD catalog /configs
RUN ["/bin/opm", "serve", "/configs", "--cache-dir=/tmp/cache", "--cache-only"]
LABEL operators.operatorframework.io.index.configs.v1=/configs
EOF
docker build -t "$CATALOG_IMAGE" -f "$catalog_build_dir"/catalog.Dockerfile "$catalog_build_dir" || exit 1
copy_image_to_registry "$CATALOG_IMAGE"

# Create OLM catalog resource
cat <<EOF | kubectl apply -f -
apiVersion: operators.coreos.com/v1alpha1
kind: CatalogSource
metadata:
  name: $catalog_name
  namespace: $K8S_NAMESPACE
spec:
  sourceType: grpc
  image: $CATALOG_IMAGE
EOF

# Wait until the catalog source of our operator is up and running
if ! "$CURRENT_PWD"/.github/scripts/waitFor.sh pods $K8S_NAMESPACE Running "--selector=olm.catalogSource=$catalog_name -o jsonpath='{..status.phase}'"; then
  exit 1;
fi

# Create a Subscription which triggers the deployment of joke operator
cat <<EOF | kubectl apply -f -
apiVersion: operators.coreos.com/v1alpha1
kind: Subscription
metadata:
  name: $NAME-subscription
  namespace: $K8S_NAMESPACE
spec:
  channel: alpha
  name: $bundle_name
  source: $catalog_name
  sourceNamespace: $K8S_NAMESPACE
EOF

# Discover the CSV name via the subscription: it's not necessarily "$bundle_name.v<version>"
# (e.g. Ping Pong's CSV is "quarkus-operator-sdk-samples-pingpong.v<version>"), but OLM always
# names CSVs "<pkg>.v<version>", so wait for installedCSV to contain ".v" once it's populated.
if ! "$CURRENT_PWD"/.github/scripts/waitFor.sh subscription $K8S_NAMESPACE ".v" "$NAME-subscription -o jsonpath='{.status.installedCSV}'"; then
  exit 1;
fi
installed_csv=$(kubectl get subscription "$NAME-subscription" -n $K8S_NAMESPACE -o jsonpath='{.status.installedCSV}')

# Wait until the operator is up and running
if ! "$CURRENT_PWD"/.github/scripts/waitFor.sh csv $K8S_NAMESPACE Succeeded "$installed_csv -o jsonpath='{.status.phase}'"; then
  exit 1;
fi

cd "$CURRENT_PWD" || exit
exit 0;
