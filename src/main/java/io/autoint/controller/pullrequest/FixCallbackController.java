package io.autoint.controller.pullrequest;

import io.autoint.dto.pullrequest.FixCallbackRequest;
import io.autoint.service.pullrequest.workflow.FixResultService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/internal/fix-runs")
public class FixCallbackController {
    private final FixResultService resultService;

    @PostMapping("/{fixRunId}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable UUID fixRunId,
            @Valid @RequestBody FixCallbackRequest request) {
        resultService.apply(fixRunId, request);
        return ResponseEntity.noContent().build();
    }
}
