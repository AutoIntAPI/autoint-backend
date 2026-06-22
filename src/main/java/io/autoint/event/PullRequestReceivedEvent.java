package io.autoint.event;

import java.util.UUID;

import io.autoint.enums.RepoProvider;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class PullRequestReceivedEvent {
    private final RepoProvider provider;
    private final String eventType;
    private final UUID repoId;
    private final Integer prNumber;
    private final String action;
    private final String title;
    private final String author;
    private final String sourceBranch;
    private final String targetBranch;
    private final Boolean merged;

    public PullRequestReceivedEvent(RepoProvider provider, String eventType, UUID repoId, Integer prNumber) {
        this(provider, eventType, repoId, prNumber, null, null, null, null, null, null);
    }
}
