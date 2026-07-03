package io.autoint.service.project;

import io.autoint.dto.project.DependencyAnalysisCallbackRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DependencyAnalysisCallbackService {
    private final ProjectDependencyAnalysisRunService runService;

    public void apply(UUID analysisRunId, DependencyAnalysisCallbackRequest request) {
        runService.applyCallback(analysisRunId, request);
    }
}
