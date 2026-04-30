package io.autoint.event;

import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class RepoReconnectedEvent {
    private final UUID repoId;
    private final UUID orgId;
    private final UUID reconnectedBy;
}
