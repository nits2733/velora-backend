# Production readiness - Cloud Run + Neon + Cloudflare (Grihvasu Deployment Plan v2)

Nothing here is deployed or verified in a real environment. Status labels: **Not yet configured**, **Not yet deployed**,
**Pending staging verification**, **Pending production verification**. Estimates are marked (E); they need a k6 run on
staging. Sources: owner's plan (`Grihvasu_Deployment_Plan.pdf`), Neon docs (connection pooling), Cloud Run container
contract. Cloud Run's `X-Forwarded-For` behaviour is **not documented in the Google page fetched** - only community
sources - so it is Pending staging verification.

Scope: backend, customer website, admin dashboard and customer mobile app are current. The professional mobile app is **Future Scope - Not Yet Developed**; it is not a readiness gap (its requirements: `FUTURE_PROFESSIONAL_APP_SECURITY.md`). Vision Studio is removed (async executor, in-memory job bytes and Stability AI items no longer apply); `V45__drop_vision_jobs.sql` exists but must **not** be run on any persistent database without explicit approval.

## A. Code/config the repo should carry before deploying (needs approval; none applied yet)
| # | Item | Type | Evidence |
|---|---|---|---|
| 1 | `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=8s` (Cloud Run gives 10 s after SIGTERM) | config | not set today |
| 2 | Dockerfile: non-root `USER`, `JAVA_TOOL_OPTIONS` e.g. `-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError -XX:+UseSerialGC` (E: default heap = 25 % of 1 GiB), `.dockerignore` additions (`docs/`, `*.pdf`, `.claude/`) | code | `Dockerfile:10-17` |
| 3 | Hikari: `minimum-idle` env-driven (plan says 0; file hard-codes 2), default pool 6 (E), `max-lifetime` < Neon idle suspend, `connection-timeout` ~15 s for cold wake, `statement_timeout`/`socketTimeout`/`connectTimeout` in JDBC | config | `application.yml:11` |
| 4 | Health: liveness group without DB (`management.endpoint.health.probes.enabled`, liveness=`ping`), permit `/actuator/health/**` - default health hits the DB and would wake a suspended Neon | config | `SecurityConfig:71-72` |
| 5 | Flyway: env-driven `FLYWAY_ENABLED` plus `FLYWAY_URL/USER/PASSWORD`; run migrations as a release step (GitHub Actions or Cloud Run Job) on Neon's **direct** endpoint with a migration role; app role gets DML only | config + CI | Flyway needs session advisory locks, unsupported on Neon's pooled endpoint |
| 6 | Production fail-fast validator: DB url not localhost, Cloudinary creds not `mock-*`/blank, CORS origins set, `local` profile not active | code | silent unsafe defaults today |
| 7 | Timeouts on Brevo and Expo `RestClient`s (none set) and send OTP e-mail **after** commit - `OtpService.generateAndSendOtp` holds a DB connection across the HTTP call | code defect | `OtpService:38,76`, `BrevoApiConfig`, `PushApiConfig` |
| 8 | Scheduled jobs: `@Scheduled` (SLA alerts 1 min, Cloudinary cleanup 1 min, OTP cleanup, rate-limit sweep) only run while an instance is alive and CPU is throttled between requests under request-based billing; SLA and cleanup sweeps lack a DB claim so 3 instances duplicate work | design | `scheduler/*`, `RateLimiterService:193` |
| 9 | Multipart: set `file-size-threshold`; Cloud Run's filesystem is memory-backed and `getBytes()` copies the upload; concurrency 20-40 (E) | config | `application.yml:15-17` |
| 10 | Structured JSON logs to stdout (Cloud Logging severity); stop logging recipient e-mails (`BrevoEmailService:88,90`) | code | no `logback-spring.xml` |
| 11 | Caffeine caches are per instance: admin changes reach other instances after TTL (categories 1 h) - shorten or accept | code | `CacheConfig` |
| 12 | E-mail: plan says Resend + MSG91 SMS; code has Brevo only (`EmailService`) and no SMS channel. Resend = small new implementation + provider switch; SMS = new channel (phone on user/OTP, DLT template) - product decision | gap | not implemented |
| 13 | Rate limiter is Postgres-only and a request never holds two pool connections (limiter calls come from non-transactional code, OSIV off) - add a guard test so nobody calls it inside `@Transactional` | test | verified by reading |
| 14 | Swagger/OpenAPI disabled via env in production; `server.error.include-message: never` | config | `SecurityConfig:68-70` |

## B. Rate limiter vs Cloud Run + Neon (verdict: keep PostgreSQL; no Redis justified)
- Atomic: conditional `UPDATE ... WHERE hits < limit`, all limits of a request in one `REQUIRES_NEW` transaction, refusals roll back; 40 concurrent guesses = exactly 5 comparisons on H2 and PG; two JVMs shared one limit.
- Connections: 3 instances x pool 6 = 18 (E) against Neon 0.25 CU `max_connections` 112 (105 usable, per Neon docs) - direct endpoint is enough; pooled (PgBouncer, transaction mode) only if instances grow.
- Latency: local PG login acquire+release ~42 ms, OTP-verify ~9 ms (measured, no network). Same-region Neon adds round trips (E: +20-60 ms per login). First hit after Neon suspend pays wake-up time (unmeasured).
- Outage: fails closed (generic 500); login needs the DB anyway.
- Growth: ~355 bytes/row incl. indexes (measured); sweep every 10 min per instance (harmless duplicates, runs only while alive; reads ignore expired rows). Monitor row count.
- Client IP key is the single point that must be right in production (below).

## C. Client IP trust - Pending staging verification
The resolver trusts nothing by default (TCP peer). Production values depend on the real path; verify with
`GET /api/admin/system/client-ip` on staging **before** setting anything:
1. Direct `*.run.app` / Cloud Run domain mapping: Google front end in front; working hypothesis (unverified) = trust 1 hop of `X-Forwarded-For` from the right.
2. Cloudflare proxy in front of Cloud Run: hypothesis 2 hops, or `CF-Connecting-IP` - only if the origin cannot be reached except through Cloudflare (otherwise forgeable). Do not assume it because the *websites* are on Cloudflare.
3. Google external Application Load Balancer: hypothesis 2 hops (3 with Cloudflare).
Env vars: `CLIENT_IP_HEADER` **or** `CLIENT_IP_TRUSTED_HOPS`, optional `CLIENT_IP_TRUSTED_PROXIES` (CIDRs). Test with a known IP, a forged `X-Forwarded-For`, and two networks; never trust the leftmost entry.
Left unset, all users share one per-IP bucket (per-account limits still hold).

## D. Deployment checklist (all Not yet configured / Not yet deployed)
- **GCP**: dedicated runtime service account with only Secret Manager accessor on named secrets; CI via Workload Identity Federation (no JSON keys) with Artifact Registry writer + Cloud Run developer; no Cloud SQL roles.
- **Cloud Run**: asia-southeast1, 1 vCPU/1 GiB, request-based billing, startup CPU boost, min 0 (1 only if cold starts hurt), **max 3**, concurrency 20-40 (E), timeout 300 s, startup probe on liveness path, budget alerts 50/80/100 %.
- **Neon**: separate staging (Free) and production (Launch); direct URL for app + migrations (pooled only if instances grow); separate migration and app roles; take a branch/restore point before each migration; autosuspend on; check Launch PITR window (unverified).
- **Secret Manager**: JWT_SECRET (32+ bytes), DB creds, Cloudinary, mail/SMS keys, Expo, Sentry DSN; mounted as env; rotation process.
- **Image**: Artifact Registry with vulnerability scanning; pin base images by digest; Docker build verified in the Boot 4.2.0 trial (553 MB, 6.7 s start, local profile).
- **HTTPS/domain**: Cloud Run domain mapping vs external load balancer (region support unverified); HSTS requires correct forwarded-proto handling (`server.forward-headers-strategy`, verify with `curl -I`).
- **Cloudflare sites**: `_headers` with CSP/Referrer-Policy; Cloudflare Access as second gate for the admin dashboard; admin role still enforced server-side.
- **Cloudinary**: signed/server uploads only; decide private/authenticated delivery for customer room photos (currently public unguessable URLs); EXIF stripping; restrict formats.
- **Resend / MSG91**: domain SPF/DKIM; DLT registration and templates; OTP spend alarms; keep per-account OTP caps.
- **GitHub Actions**: environment protection for production, secret scanning, dependency review, migration step before deploy.
- **Sentry + Cloud Logging**: scrub PII (e-mails, OTPs, tokens); alerts on 5xx and DB errors.
- **Backups**: nightly `pg_dump` over the direct URL to an independent private bucket, 30-day retention, encrypted, separate credentials, monthly restore drill.
- **Migrations**: V44 (rate limiter) and V45 (drops `vision_jobs`) are untested on Neon; run on a staging branch first; fresh databases lack V21 (a documented gap) - run a full migrate on an empty Neon branch.
- **Admin bootstrap**: replace the seeded `admin@velora.com` account and password (see audit #8) before launch.
- **Privacy/DPDP (needs counsel)**: consent/notice, retention and deletion (account deletion exists; `vision_jobs` is dropped by V45), breach notification, processor agreements with Neon/Cloudinary/Google/mail/SMS providers.
- **Load test** on staging with k6: login, OTP, upload, cold start, at pool 6 / concurrency 40 / 3 instances.

## E. Spring Boot upgrade path (independent of deployment)
Trials (isolated copies, Java 21): 3.5.16 = 28 advisories left; 4.1.3 = 1; **4.2.0 = 1 (Guava), 0 with a `dependencyManagement` pin to 33.7.2-jre**. 4.2.0 trial: 1192 tests / 0 failures / 23 skipped; 18 PG staging tests passed; Flyway applied; boot + smoke OK; Docker image builds. Required work: parent + starters (`aspectj`, `webmvc`, `flyway`), `springboot4-dotenv` (the old dotenv silently stops loading `.env`), Jackson 3 imports (6 main files), `DaoAuthenticationProvider` constructor, `getParameterValidationResults`, `spring.jackson.datatype.datetime` property, `AuditLogSpecifications` null Specification (Spring Data 4 throws), ~50 test files. Trial copy predates the Vision removal; redo on the current tree. Not verified live: Cloudinary, Brevo, Expo, Google sign-in. Separate bug found on both versions: unknown paths return 500 (`GlobalExceptionHandler` catch-all swallows `NoResourceFoundException`).
