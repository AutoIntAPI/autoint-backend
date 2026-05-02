package io.autoint.event;

import io.autoint.enums.RepoProvider;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class WebhookReceivedEvent {
    private final RepoProvider provider;
    private final String eventType;
    private final UUID repoId;
    private final Integer prNumber;
}
