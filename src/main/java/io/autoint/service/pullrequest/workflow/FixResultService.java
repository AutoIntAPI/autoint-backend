package io.autoint.service.pullrequest.workflow;

import io.autoint.dto.pullrequest.FixCallbackRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class FixResultService {
    private final FixRunPersistenceService persistenceService;

    public void apply(UUID runId, FixCallbackRequest request) {
        log.info("Applying fix callback. runId={}, status={}, gatewayFixId={}",
                runId, request.status(), request.fixId());
        persistenceService.applyCallback(runId, request);
    }
}
