package io.quarkiverse.operatorsdk.runtime;

import jakarta.inject.Singleton;

import io.quarkus.kubernetes.client.KubernetesClientJsonMapperBuilderCustomizer;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Singleton
public class KubernetesClientObjectMapperCustomizer implements KubernetesClientJsonMapperBuilderCustomizer {

    @Override
    public void customize(JsonMapper.Builder builder) {
        builder.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    }
}
