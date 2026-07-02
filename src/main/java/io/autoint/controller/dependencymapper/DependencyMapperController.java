package io.autoint.controller.dependencymapper;

import io.autoint.service.gateway.GatewayDependencyMapperClient;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ApiCall;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceApi;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceDependency;
import io.autoint.service.gateway.GatewayDependencyMapperClient.ServiceDetails;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dependency-mapper")
@RequiredArgsConstructor
public class DependencyMapperController {

    private final GatewayDependencyMapperClient client;

    @GetMapping("/services/{serviceId}")
    public ServiceDetails getServiceDetails(@PathVariable String serviceId) {
        return client.getService(serviceId);
    }

    @GetMapping("/services/{serviceId}/dependencies")
    public List<ServiceDependency> getServiceDependencies(@PathVariable String serviceId) {
        return client.getDependencies(serviceId);
    }

    @GetMapping("/services/{serviceId}/apis")
    public List<ServiceApi> getServiceApis(@PathVariable String serviceId) {
        return client.getApis(serviceId);
    }

    @GetMapping("/apis/{apiId}/calls")
    public List<ApiCall> getApiCalls(@PathVariable String apiId) {
        return client.getApiCalls(apiId);
    }
}
