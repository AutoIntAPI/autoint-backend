package io.autoint.service.integration.github.webhook;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.autoint.enums.PRStatus;
import io.autoint.event.PullRequestReceivedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
@RequiredArgsConstructor
public class GitHubPullRequestReceivedEventListener {

	private final GitHubPullRequestPersistenceService persistenceService;

	@EventListener
	public void onPullRequestReceivedEvent(PullRequestReceivedEvent event) {

		PRStatus status = resolveStatus(event);
		log.info("[PullRequestReceivedEvent] Handling event for repoId={}, prNumber={}, action={}",
				event.getRepoId(), event.getPrNumber(), event.getAction());
		persistenceService.upsert(event, status);
	}

	private PRStatus resolveStatus(PullRequestReceivedEvent event) {
		if (!"closed".equals(event.getAction())) {
			return PRStatus.OPEN;
		}
		return Boolean.TRUE.equals(event.getMerged()) ? PRStatus.MERGED : PRStatus.CLOSED;
	}
}
