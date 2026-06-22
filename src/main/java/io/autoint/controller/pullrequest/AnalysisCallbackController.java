package io.autoint.controller.pullrequest;

import io.autoint.dto.pullrequest.AnalysisCallbackRequest;
import io.autoint.service.pullrequest.workflow.AnalysisResultService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/internal/pull-request-analyses")
public class AnalysisCallbackController {
    private final AnalysisResultService resultService;

    @PostMapping("/{runId}/callback")
    public ResponseEntity<Void> callback(@PathVariable UUID runId, @Valid @RequestBody AnalysisCallbackRequest request) {
        resultService.apply(runId, request.taskId(), request.status(), request.report(), request.error());
        return ResponseEntity.noContent().build();
    }
}
