package io.autoint.event;

import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class PRBlockedEvent {
    private final UUID prId;
    private final UUID repoId;
    private final UUID blockedBy;
    private final String reason;
}
