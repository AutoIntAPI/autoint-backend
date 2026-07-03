package io.autoint.controller.project;

import io.autoint.dto.project.DependencyAnalysisCallbackRequest;
import io.autoint.service.project.DependencyAnalysisCallbackService;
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
@RequestMapping("/api/v1/internal/dependency-analyses")
public class DependencyAnalysisCallbackController {
    private final DependencyAnalysisCallbackService callbackService;

    @PostMapping("/{analysisRunId}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable UUID analysisRunId,
            @Valid @RequestBody DependencyAnalysisCallbackRequest request) {
        callbackService.apply(analysisRunId, request);
        return ResponseEntity.noContent().build();
    }
}
