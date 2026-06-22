package io.autoint.service.integration.github.webhook;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.autoint.entity.Repo;
import io.autoint.enums.RepoProvider;
import io.autoint.event.PullRequestReceivedEvent;
import io.autoint.exception.NotFoundException;
import io.autoint.exception.UnauthorizedException;
import io.autoint.repository.repo.RepoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class WebhookService {

	private final RepoRepository repoRepository;
	private final GitHubWebhookPayloadParser payloadParser;
	private final GitHubWebhookSignatureVerifier signatureVerifier;
	private final ApplicationEventPublisher eventPublisher;

	@Transactional
	public void handleGitHubWebhook(String eventType, String signatureHeader, String rawBody) {
		// validate inputs
		if (eventType == null || eventType.isBlank()) {
			throw new IllegalArgumentException("X-GitHub-Event header is missing.");
		}

		// extract payload and verify signature
		GitHubWebhookPayload payload = payloadParser.parse(rawBody);
		Repo repo = repoRepository.findByProviderAndFullName(RepoProvider.GITHUB, payload.fullName())
				.orElseThrow(() -> new NotFoundException(
						"No connected GitHub repository found for: " + payload.fullName()));

		if (!signatureVerifier.isValid(rawBody, signatureHeader, repo.getWebhookSecret())) {
			throw new UnauthorizedException("Invalid GitHub webhook signature.");
		}

		// filter out unhandled event types
		if (!"pull_request".equals(eventType)) {
			log.warn("Unhandled GitHub event type: {}", eventType);
			return;
		}

		if (payload.prNumber() == null || payload.title() == null) {
			log.warn("GitHub PR event missing required fields - skipping.");
			return;
		}

		log.info("Publishing GitHub webhook event for repoId={}, prNumber={}, action={}",
				repo.getId(), payload.prNumber(), payload.action());

		// publish event for further processing
		eventPublisher.publishEvent(new PullRequestReceivedEvent(
				RepoProvider.GITHUB,
				eventType,
				repo.getId(),
				payload.prNumber(),
				payload.action(),
				payload.title(),
				payload.author(),
				payload.sourceBranch(),
				payload.targetBranch(),
				payload.merged()));
	}
}
