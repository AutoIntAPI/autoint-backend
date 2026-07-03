package io.autoint.service.pullrequest.workflow.analysis;

import java.util.UUID;

import org.springframework.stereotype.Service;

import io.autoint.service.pullrequest.workflow.FixRunPersistenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PullRequestAnalysisFixReservationService {
	private final FixRunPersistenceService fixRunPersistenceService;

	public UUID reserveIfAutomatic(PullRequestAnalysisDispatchContext context) {
		if (!context.project().isAutomaticFix()) {
			return null;
		}
		UUID fixId = fixRunPersistenceService.reserveAutomaticFixRun(context.run()).getId();
		log.info("Reserved automatic fix run for PR analysis. runId={}, fixId={}",
				context.run().getId(), fixId);
		return fixId;
	}
}
