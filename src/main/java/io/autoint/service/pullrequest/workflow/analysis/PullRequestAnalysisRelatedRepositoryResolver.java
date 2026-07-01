package io.autoint.service.pullrequest.workflow.analysis;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.entity.Repo;
import io.autoint.enums.RepoStatus;
import io.autoint.repository.project.ProjectRepoAttachmentRepository;
import io.autoint.service.gateway.GatewayDiffAnalysisClient;
import io.autoint.service.pullrequest.workflow.GitHubRepoTokenResolver;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PullRequestAnalysisRelatedRepositoryResolver {
	private final ProjectRepoAttachmentRepository attachmentRepository;
	private final GitHubRepoTokenResolver tokenResolver;

	public List<GatewayDiffAnalysisClient.RelatedRepository> resolve(UUID projectId, UUID sourceRepoId) {
		return attachmentRepository.findReposByProjectId(projectId).stream()
				.filter(related -> !related.getId().equals(sourceRepoId))
				.filter(this::isUsableRelatedRepository)
				.map(this::toRelatedRepository)
				.toList();
	}

	private boolean isUsableRelatedRepository(Repo repo) {
		return repo.getStatus() == RepoStatus.CONNECTED || repo.getStatus() == RepoStatus.SCANNING;
	}

	private GatewayDiffAnalysisClient.RelatedRepository toRelatedRepository(Repo repo) {
		String relatedToken = tokenResolver.resolveAccessToken(repo);
		return new GatewayDiffAnalysisClient.RelatedRepository(
				repo.getId().toString(),
				repo.getFullName(),
				repo.getRepositoryUrl(),
				relatedToken,
				repo.getDefaultBranch());
	}
}
