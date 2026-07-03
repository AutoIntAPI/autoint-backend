package io.autoint.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import io.autoint.dto.pullrequest.BreakingChangeResponse;
import io.autoint.dto.pullrequest.DependencyImpactResponse;
import io.autoint.dto.pullrequest.LLMAnalysisResponse;
import io.autoint.dto.pullrequest.PRCommentResponse;
import io.autoint.dto.pullrequest.PullRequestDetailResponse;
import io.autoint.dto.pullrequest.PullRequestSummaryResponse;
import io.autoint.entity.PRComment;
import io.autoint.entity.PullRequest;

@Component
public class PullRequestMapper {

    public PullRequestSummaryResponse toSummary(
            PullRequest pr,
            int breakingChangesCount,
            String highestSeverity) {
        return PullRequestSummaryResponse.builder()
                .id(pr.getId())
                .repositoryId(pr.getRepo().getId())
                .repositoryName(pr.getRepo().getName())
                .repositoryFullName(pr.getRepo().getFullName())
                .prNumber(pr.getPrNumber())
                .title(pr.getTitle())
                .author(pr.getAuthor())
                .status(pr.getStatus().name())
                .analysisStatus(pr.getAnalysisStatus().name())
                .breakingChangesCount(breakingChangesCount)
                .highestSeverity(highestSeverity)
                .createdAt(pr.getCreatedAt())
                .analyzedAt(pr.getAnalysisCompletedAt())
                .build();
    }

    public PullRequestDetailResponse toDetail(
            PullRequest pr,
            List<BreakingChangeResponse> breakingChanges,
            DependencyImpactResponse dependencyImpact,
            LLMAnalysisResponse llmAnalysis) {
        return PullRequestDetailResponse.builder()
                .id(pr.getId())
                .repositoryId(pr.getRepo().getId())
                .repositoryName(pr.getRepo().getName())
                .repositoryFullName(pr.getRepo().getFullName())
                .prNumber(pr.getPrNumber())
                .title(pr.getTitle())
                .description(pr.getDescription())
                .author(pr.getAuthor())
                .sourceBranch(pr.getSourceBranch())
                .targetBranch(pr.getTargetBranch())
                .status(pr.getStatus().name())
                .analysisStatus(pr.getAnalysisStatus().name())
                .analysisStartedAt(pr.getAnalysisStartedAt())
                .analysisCompletedAt(pr.getAnalysisCompletedAt())
                .breakingChanges(breakingChanges)
                .dependencyImpact(dependencyImpact)
                .llmAnalysis(llmAnalysis)
                .build();
    }

    public PRCommentResponse toCommentResponse(PRComment comment) {
        return PRCommentResponse.builder()
                .commentId(comment.getId())
                .content(comment.getContent())
                .authorId(comment.getAuthorId())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
