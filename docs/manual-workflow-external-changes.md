# Manual workflow external service changes

The Spring backend and frontend intentionally do not modify the gateway or either engine. Manual workflows remain disabled until these contracts are deployed.

## Prompt for the gateway developer

Update the FastAPI gateway while keeping it as the only facade between the Spring backend and internal services.

1. Extend `POST /api/v1/diff-engine/diff-analyze` with `analysis_run_id`, `analysis_instructions`, `preferred_review_style`, and `include_security_review`.
2. Add the gateway-owned callback `POST /api/v1/diff-engine/analyses/{analysis_run_id}/callback`. Give that URL to the diff engine and relay its normalized terminal callback to `POST {BACKEND_BASE_URL}/api/v1/internal/pull-request-analyses/{analysis_run_id}/callback`.
3. Add `GET /api/v1/diff-engine/tasks/{task_id}` and proxy the diff-engine task-result endpoint without hiding statuses or errors.
4. Add `GET /api/v1/fix-generation/fixes/{run_id}`.
5. Accept and forward a fresh `github_access_token` on fix resume.
6. Remove `POST /api/v1/fix-generation/run-workflow`.
7. Publish stable Pydantic response models for dependency-mapper routes. Service responses must expose `id`, `name`, `repository_id`, and `repository_url`; APIs must expose `id`, `method`, and `endpoint`; calls must expose `id` and `file_path`; dependencies must expose `service_id` and `depends_on_service_id`. List routes return JSON arrays.
8. Use separate analysis and fix timeouts; fix start and resume require at least 180 seconds.
9. Do not add authentication yet. Never log tokens, callback secrets, or authorization headers.
10. Update OpenAPI and cover proxy routes, callback relay, errors, timeouts, and secret redaction.

## Prompt for the diff-engine developer

Add durable callback and polling support without calling the Spring backend directly.

1. Extend the request with `analysis_run_id`, `caller_callback_url`, `analysis_instructions`, `preferred_review_style`, and `include_security_review`.
2. Persist task ID, analysis-run ID, status, result/error, callback URL, and timestamps.
3. Add `GET /api/v1/analysis/tasks/{task_id}`.
4. Persist terminal results before calling the gateway callback; retain results when callback delivery fails.
5. Persist and callback structured failures.
6. Treat no-AI-task as an immediate successful empty report.
7. Return summary, confidence, suggested actions, and per-change recommendations.
8. Include project review configuration in the AI prompt.
9. Preserve the immediate `{status, message, task_id}` start response.
10. Add completion, failure, polling, duplicate callback, empty report, and customization tests.

## Prompt for the fix-engine developer

Make fix runs durable and queryable while preserving start/resume semantics.

1. Replace `MemorySaver` with a persistent PostgreSQL LangGraph checkpointer.
2. Add `GET /fixes/{run_id}` using the start/resume serialized run shape.
3. Add `github_access_token` to resume and replace expired credentials before GitHub work.
4. Never persist, return, or log access tokens.
5. Preserve interactive review and all decision aliases.
6. Create a draft PR only after explicit acceptance.
7. Ensure paused runs survive process/container restarts.
8. Add persistence, refreshed-token, decision-alias, and secret-redaction tests.
