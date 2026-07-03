package io.autoint.controller.pullrequest;

import io.autoint.dto.pullrequest.WorkflowCapabilitiesResponse;
import io.autoint.service.gateway.WorkflowCapabilityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/workflow-capabilities")
public class WorkflowCapabilityController {
    private final WorkflowCapabilityService capabilityService;

    @GetMapping
    public ResponseEntity<WorkflowCapabilitiesResponse> getCapabilities() {
        return ResponseEntity.ok(capabilityService.getCapabilities());
    }
}
