package io.autoint.service.project;

import io.autoint.dto.project.DependencyAnalysisCallbackRequest;
import io.autoint.entity.ProjectDependencyAnalysisRun;
import io.autoint.exception.BadRequestException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DependencyAnalysisCallbackService {
    private final ProjectDependencyAnalysisRunService runService;

    @Transactional(readOnly = true)
    public void apply(UUID analysisRunId, DependencyAnalysisCallbackRequest request) {
        if (request.analysisRunId() == null || !analysisRunId.equals(request.analysisRunId())) {
            throw new BadRequestException("Callback analysis_run_id does not match URL path: " + analysisRunId);
        }

        ProjectDependencyAnalysisRun run = runService.find(analysisRunId);
        if (run == null) {
            log.info("Ignoring dependency analysis callback for unknown run. analysisRunId={}, status={}",
                    analysisRunId, request.status());
            return;
        }

        log.info(
                "Received dependency analysis callback. analysisRunId={}, projectId={}, storedProjectId={}, status={}",
                analysisRunId,
                request.projectId(),
                run.getProject().getId(),
                request.status());
    }
}
