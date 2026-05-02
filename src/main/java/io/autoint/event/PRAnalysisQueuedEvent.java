package io.autoint.event;

import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class PRAnalysisQueuedEvent {
    private final UUID prId;
    private final UUID repoId;
    private final UUID analysisJobId;
    private final boolean forceReanalyze;
}
