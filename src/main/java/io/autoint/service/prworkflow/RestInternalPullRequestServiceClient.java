package io.autoint.service.prworkflow;

import io.autoint.configuration.InternalPullRequestServiceProperties;
import io.autoint.exception.BadRequestException;
import io.autoint.model.dto.internal.InternalPullRequestWorkflowRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Slf4j
public class RestInternalPullRequestServiceClient {

    private final InternalPullRequestServiceProperties properties;
    private final RestClient restClient;

    public RestInternalPullRequestServiceClient(InternalPullRequestServiceProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory(properties))
                .build();
    }

    public void dispatch(InternalPullRequestWorkflowRequest request) {
        String baseUrl = properties.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BadRequestException("Internal pull request service base URL is not configured.");
        }

        try {
            restClient.post()
                    .uri(buildUri(baseUrl, request))
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            log.warn("Internal pull request service dispatch failed for {} request {}: {}",
                    request.action(), request.requestId(), ex.getMessage());
        }
    }

    private String buildUri(String baseUrl, InternalPullRequestWorkflowRequest request) {
        String path = properties.getActPath();
        if (path == null || path.isBlank()) {
            throw new BadRequestException("Internal pull request service act path is not configured.");
        }
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        return UriComponentsBuilder.fromUriString(baseUrl)
                .path(normalizedPath)
                .buildAndExpand(request.prId())
                .toUriString();
    }

    private SimpleClientHttpRequestFactory requestFactory(InternalPullRequestServiceProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeout());
        factory.setReadTimeout(properties.getReadTimeout());
        return factory;
    }
}
