package io.autoint.event;

import io.autoint.entity.Repo;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ReposAsyncAnalysisRequestedEvent {
    private final UUID projectId;
    private final UUID callerId;
    private final List<Repo> repos;
}
