# Phase 1 closure and remaining findings

Date 2026-12-15. Everything below is **uncommitted**; nothing was pushed, deployed, or run against Neon.

## Closed (implemented + tested)
- Atomic OTP attempt counting; Postgres shared rate limiter (V44); provider-independent `ClientIpResolver` (peer by default; forwarded header only if operator declares it and peer is a trusted proxy).
- Finding #1 (professional publishing): re-investigated as a business-rule gap; professional items DRAFT-only, status/badge/displayOrder admin-only, APPROVED required.
- Quotation integrity: `@Digits` bounds, amount = qty x price, <=50 lines; booking-row pessimistic lock serialises accept/reject/cancel (H2 race test: exactly one winner in 25 rounds).
- Uploads: `/api/uploads` shares validator + limiter; EXIF stripped (JPEG/PNG); stored image URLs restricted (`ImageUrlPolicy`).
- Vision Studio removed (code, config, docs). `V45__drop_vision_jobs.sql` added, verified on a disposable PG 16 only.

## Test results
Full suite: 827 tests, 0 failures, 0 errors, 23 skipped (H2). PG staging tests passed earlier on disposable PG 16 (before this stretch's remediation; not re-run). Concurrency lock verified on H2 only; Postgres row-lock behaviour not yet exercised.

## Remaining (not implemented, awaiting approval)
- A1 seeded admin credential (`admin@velora.com`) printed in README/DATA_SETUP/V4 comment: rotate via new migration/SQL, remove from docs; production state unverified.
- Customer room photos are public unguessable Cloudinary URLs; private/signed delivery is an architectural decision.
- A2 access tokens survive password change <=15 min; G1 Google link keeps pre-registered password hash; refresh reuse detection.
- R1 Swagger public in all profiles; E1 framework 404/405/415 -> 500; `include-message: always`; LIKE wildcard escaping.
- Deployment items (Pending staging/production verification): see `PRODUCTION_READINESS.md`.
- Separate decisions: run V45 on persistent DB; Spring Boot 4.2.0 migration (isolated trial: 1 advisory -> 0 with Guava pin; redo on current tree).
- Professional app: Future Scope, see `FUTURE_PROFESSIONAL_APP_SECURITY.md`.

## Hardening round 2 (implemented, uncommitted; admin credential deliberately excluded)
| Item | Change | Test |
|---|---|---|
| R1 Swagger public | `springdoc` api-docs/UI off unless `SWAGGER_ENABLED=true` (local profile enables) | `SwaggerDisabledTest` |
| E1 framework errors -> 500 | `GlobalExceptionHandler` maps unknown path 404, wrong method 405, unsupported/unacceptable media type 415/406 | `HardeningIntegrationTest` |
| E2 / `include-message` | 503 handler logs, returns a fixed message; `server.error.include-message/binding-errors: never` | existing web tests |
| A2 token survives password change | `JwtAuthFilter` rejects access tokens issued before `passwordChangedAt` (second precision) | `HardeningIntegrationTest` |
| G1 Google link keeps password | Linking Google to an **unverified** password account replaces the password with a random one, marks verified, revokes refresh tokens; verified accounts keep their password | `HardeningIntegrationTest` |
| LIKE wildcards | `LikeEscape` used by booking/portfolio/professional specifications (`%`, `_`, `\` match literally) | `LikeEscapeTest` |
| Refresh parallel use | `consumeAndRotate` takes a row lock; one of two parallel uses wins | `HardeningIntegrationTest` (H2) |
| Outbound timeouts | Brevo and Expo `RestClient`: connect 5 s, read 10 s | none (config) |
| Shutdown / container | `server.shutdown=graceful` (8 s phase); Dockerfile non-root user, `MaxRAMPercentage=60`, `ExitOnOutOfMemoryError` | not built here (no Docker build run) |

Full suite after round 2: 834 tests, 0 failures, 0 errors, 23 skipped.

Not done: customer room-photo private delivery (needs signed/authenticated Cloudinary delivery plus client changes - owner decision); refresh-token reuse detection (cleanup deletes revoked rows and legitimate retries would log users out); OTP e-mail after commit, Hikari/health-probe/Flyway release-step items (deployment-specific, see `PRODUCTION_READINESS.md`). Operators who rely on Swagger in a deployed environment must now set `SWAGGER_ENABLED=true`.
