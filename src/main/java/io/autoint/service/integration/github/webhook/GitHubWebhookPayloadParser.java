package io.autoint.service.integration.github.webhook;

import java.io.IOException;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class GitHubWebhookPayloadParser {

	private final ObjectMapper objectMapper;

	public GitHubWebhookPayload parse(String rawBody) {
		try {
			JsonNode root = objectMapper.readTree(rawBody);
			JsonNode repositoryNode = root.path("repository");
			JsonNode pullRequestNode = root.path("pull_request");

			return new GitHubWebhookPayload(
					lowerCase(textValue(repositoryNode, "full_name")),
					textValue(root, "action"),
					integerValue(root, "number"),
					textValue(pullRequestNode, "title"),
					nestedTextValue(pullRequestNode, "user", "login"),
					nestedTextValue(pullRequestNode, "head", "ref"),
					nestedTextValue(pullRequestNode, "base", "ref"),
					booleanValue(pullRequestNode, "merged"));
		} catch (IOException | RuntimeException ex) {
			throw new IllegalArgumentException("Invalid GitHub webhook payload.", ex);
		}
	}

	private String textValue(JsonNode node, String fieldName) {
		JsonNode value = node.path(fieldName);
		return value.isTextual() ? value.asText() : null;
	}

	private String lowerCase(String value) {
		return value != null ? value.toLowerCase(Locale.ROOT) : null;
	}

	private String nestedTextValue(JsonNode node, String parentField, String childField) {
		JsonNode nestedNode = node.path(parentField);
		return textValue(nestedNode, childField);
	}

	private Integer integerValue(JsonNode node, String fieldName) {
		JsonNode value = node.path(fieldName);
		return value.canConvertToInt() ? value.asInt() : null;
	}

	private Boolean booleanValue(JsonNode node, String fieldName) {
		JsonNode value = node.path(fieldName);
		return value.isBoolean() ? value.asBoolean() : null;
	}
}

record GitHubWebhookPayload(
		String fullName,
		String action,
		Integer prNumber,
		String title,
		String author,
		String sourceBranch,
		String targetBranch,
		Boolean merged) {
}
