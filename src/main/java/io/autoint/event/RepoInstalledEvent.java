package io.autoint.event;

import io.autoint.enums.RepoProvider;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class RepoInstalledEvent {
    private final UUID repoId;
    private final UUID projectId;
    private final UUID projectRepoId;
    private final UUID orgId;
    private final UUID installedBy;
    private final RepoProvider provider;
}
