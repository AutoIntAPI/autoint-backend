package io.autoint.service.integration.github.webhook;

import org.springframework.stereotype.Service;

import io.autoint.entity.PullRequest;
import io.autoint.entity.Repo;
import io.autoint.enums.AnalysisStatus;
import io.autoint.enums.PRStatus;
import io.autoint.event.PullRequestReceivedEvent;
import io.autoint.exception.NotFoundException;
import io.autoint.repository.pullrequest.PullRequestRepository;
import io.autoint.repository.repo.RepoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class GitHubPullRequestPersistenceService {

	private final RepoRepository repoRepository;
	private final PullRequestRepository pullRequestRepository;

	public void upsert(PullRequestReceivedEvent event, PRStatus status) {
		PullRequest pullRequest = pullRequestRepository
				.findByRepoIdAndPrNumber(event.getRepoId(), event.getPrNumber())
				.orElseGet(() -> createPullRequest(event));

		pullRequest.setTitle(event.getTitle() != null ? event.getTitle() : "");
		pullRequest.setAuthor(event.getAuthor() != null ? event.getAuthor() : "unknown");
		pullRequest.setSourceBranch(event.getSourceBranch() != null ? event.getSourceBranch() : "");
		pullRequest.setTargetBranch(event.getTargetBranch() != null ? event.getTargetBranch() : "");
		pullRequest.setStatus(status);

		pullRequestRepository.save(pullRequest);
		log.info("[PullRequestReceivedEvent] Upserted GitHub PR repoId={}, prNumber={}, status={}",
				event.getRepoId(), event.getPrNumber(), status);
	}

	private PullRequest createPullRequest(PullRequestReceivedEvent event) {
		Repo repo = repoRepository.findById(event.getRepoId())
				.orElseThrow(() -> new NotFoundException(
						"No repository found for id: " + event.getRepoId()));

		return PullRequest.builder()
				.repo(repo)
				.prNumber(event.getPrNumber())
				.analysisStatus(AnalysisStatus.PENDING)
				.build();
	}
}
