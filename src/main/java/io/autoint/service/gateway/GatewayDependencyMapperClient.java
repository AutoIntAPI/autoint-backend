package io.autoint.service.gateway;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.autoint.config.GatewayProperties;
import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class GatewayDependencyMapperClient {
    private final RestClient client;

    public GatewayDependencyMapperClient(GatewayProperties properties) {
        client = GatewayClientSupport.create(properties.getBaseUrl(), properties.getConnectTimeout(),
                properties.getAnalysisTimeout());
    }

    public List<ServiceSummary> listServices() {
        return getList("/api/v1/dependency-mapper/services", new ParameterizedTypeReference<>() {});
    }

    public ServiceDetails getService(String id) {
        return get("/api/v1/dependency-mapper/services/" + id, ServiceDetails.class);
    }

    public List<ServiceDependency> getDependencies(String id) {
        return getList("/api/v1/dependency-mapper/services/" + id + "/dependencies",
                new ParameterizedTypeReference<>() {});
    }

    public List<ServiceDependency> getAllDependencies() {
        return getList("/api/v1/dependency-mapper/services/dependencies/all",
                new ParameterizedTypeReference<>() {});
    }

    public List<ServiceApi> getApis(String id) {
        return getList("/api/v1/dependency-mapper/services/" + id + "/apis",
                new ParameterizedTypeReference<>() {});
    }

    public List<ApiCall> getApiCalls(String id) {
        return getList("/api/v1/dependency-mapper/apis/" + id + "/calls",
                new ParameterizedTypeReference<>() {});
    }

    private <T> T get(String path, Class<T> type) {
        try {
            return client.get().uri(path).retrieve().body(type);
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Dependency mapper request", ex);
        }
    }

    private <T> List<T> getList(String path, ParameterizedTypeReference<List<T>> type) {
        try {
            List<T> result = client.get().uri(path).retrieve().body(type);
            return result == null ? List.of() : result;
        } catch (RestClientException ex) {
            throw GatewayClientSupport.translate("Dependency mapper request", ex);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceSummary(String id, String name,
            @JsonProperty("repository_id") @JsonAlias("repo_id") String repositoryId,
            @JsonProperty("repository_url") @JsonAlias({"repo_url", "repository"}) String repositoryUrl) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceDetails(String id, String name,
            @JsonProperty("repository_id") @JsonAlias("repo_id") String repositoryId,
            @JsonProperty("repository_url") @JsonAlias({"repo_url", "repository"}) String repositoryUrl) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceDependency(@JsonProperty("service_id") String serviceId,
            @JsonProperty("depends_on_service_id") @JsonAlias("target_service_id") String dependsOnServiceId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceApi(String id, String method, @JsonAlias({"path", "endpoint_url"}) String endpoint) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ApiCall(String id,
            @JsonProperty("service_from_id") @JsonAlias({"serviceFromId", "source_service_id"}) String serviceFromId,
            @JsonProperty("service_to_id") @JsonAlias({"serviceToId", "target_service_id"}) String serviceToId,
            @JsonProperty("file_path") @JsonAlias("foundIn") String filePath) {}
}
