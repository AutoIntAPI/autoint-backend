package io.autoint.event;

import io.autoint.enums.RepoProvider;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class RepoConnectedEvent {
    private final UUID repoId;
    private final UUID orgId;
    private final UUID connectedBy;
    private final RepoProvider provider;
}
