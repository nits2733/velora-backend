# Authentication abuse protection

Covers OTP attempt limits, the shared rate limiter and trusted client-IP resolution (security audit, phase 1).
No request or response shape changed; new refusals are `429` with a `Retry-After` header.

## OTP attempts
- Each OTP accepts at most `app.otp.max-attempts` (default 5) guesses. A guess is spent by **one atomic
  `UPDATE ... WHERE attempt_count < max`** *before* the code is compared, so concurrent guesses cannot exceed the
  limit. When none are left the OTP is deleted (`429`, "request a new OTP").
- Success consumes the OTP with an atomic `DELETE`; of two concurrent correct submissions only one wins.
- Failures are signalled by throwing, so the transactions that run an OTP check use
  `noRollbackFor = {InvalidOtpException, OtpExpiredException, MaxOtpAttemptsException}` (`OtpService.verifyOtp`,
  `AuthService.verifyEmail`, `AuthService.verifyLoginOtp`). Without it the counted attempt rolled back with the
  exception. Any **new** caller that wraps `verifyOtp` in its own transaction must list the same exceptions.
- Applies to all three flows: sign-up (`verify-email`), login (`verify-login-otp`), password reset (`verify-reset-otp`).

## Shared rate limiter
Counters live in PostgreSQL (`rate_limit_counters`, V44) - the only infrastructure every instance already shares; no
Redis was introduced. One row per (scope, identifier, window); the window index is part of the key. Taking a slot is
`UPDATE ... SET hits = hits + 1 WHERE bucket_key = ? AND hits < ?` (atomic, row-locked), the first hit is an
`INSERT` whose primary-key conflict is retried as an update. **All limits of one request are taken in a single
`REQUIRES_NEW` transaction** (keys sorted for lock ordering); a refusal rolls the whole transaction back, so a refused
request leaves no counters behind. A counted attempt survives a failing request. Safe across instances and restarts.
Expired rows are swept every 10 min (`DELETE ... WHERE expires_at < now`, served by `idx_rate_limit_counters_expires_at`).
If PostgreSQL is unreachable the limiter fails **closed** (generic 500 via `GlobalExceptionHandler`); login is
impossible without the DB anyway.
Account identifiers are normalised (trim + lower-case) and SHA-256 hashed - no email addresses in the table.

| Endpoint | Limits (defaults, per fixed window) |
|---|---|
| `/auth/login`, `/auth/admin/login` | failed attempts: per account+IP 5/15 min and 15/day; per IP 40/15 min; per account (all IPs) 30/h (waived for known clients, below) |
| login OTP e-mails (after a correct password) | per account 6/h (`app.rate-limit.login-otp-issue-*`) |
| `/auth/register` | per IP 10/h; per email 3/h |
| `/auth/resend-verification-otp` | per IP 10/15 min; per email 5/h |
| `/auth/forgot-password` | per IP 5/15 min; per email 5/h |
| `/auth/verify-email`, `/verify-login-otp`, `/verify-reset-otp` | per IP 10/min; per account+IP 15/15 min (plus the per-OTP limit above) |
| `/auth/google` | per IP 30/15 min |
| `/api/media/upload` | per user (or IP) 20/h |

All overridable under `app.rate-limit.*` (`RateLimitProperties`).

**Login counts only failed guesses.** A slot is taken before the password is checked (so parallel guesses cannot
slip through) and handed back unless Spring reports `BadCredentialsException`; a correct password that fails later
(unverified, suspended, OTP cooldown) is not a guess. Customer probing of `/admin/login` is a bad credential too.

**Known clients (account lock-out defence).** The all-IP 30/h account ceiling could be used to lock a victim out.
An IP that completed password **and** OTP login for an account within `app.rate-limit.known-client-ttl` (30 days) is
stored as a marker row `known:<acct>|<ip>` (refreshed at every successful login). For that IP the account ceiling is
waived; the strict per-(account,IP) limits still apply. Strangers are throttled with a bounded `Retry-After`.
Residual: a legitimate user on a *new* IP during an active attack waits at most one window (1 h).

**No permanent lockout, no enumeration.** Every limit is a time window (`Retry-After` says when it lifts); an
attacker can hold a victim out at most one window, and only from the all-IP account ceiling. Account limits apply
to the address whether or not it is registered, and forgot-password/resend are limited *before* the account lookup,
so the response never depends on whether the account exists. The OTP resend-cooldown `429` is now swallowed for the
two unauthenticated flows (it used to reveal that an address was registered).

## Client IP
`ClientIpResolver` decides the key. It is provider-independent: no hosting provider's behaviour is assumed.
Default: the TCP peer address; **every forwarded header is ignored**. A private or loopback peer is *not* proof of
a trusted proxy. A forwarded value is used only if the operator has explicitly declared a trusted proxy and the
value is a literal IP:
- `CLIENT_IP_HEADER=<name>` - a header your edge proxy sets **and overwrites** on every request.
- `CLIENT_IP_TRUSTED_HOPS=N` - read `X-Forwarded-For` N entries from the **right** (N = the number of proxies you
  operate that append to it); anything left of that is client-written and ignored. The leftmost entry is never used.
- `CLIENT_IP_TRUSTED_PROXIES=<cidr,cidr>` (optional) - peer addresses the proxy connects from; when set, forwarded
  values are believed only if the TCP peer is inside one. Leave empty only if every request is guaranteed to arrive
  through the proxy (e.g. ingress locked to it); otherwise a direct caller could forge the header.
- IPv6 clients are keyed by their /64.
Setting header or hops IS the trust declaration; choose them from the **observed** network path, not from a guess
about a provider (do not assume `CF-Connecting-IP` merely because a site is on Cloudflare, and never trust the first or
last `X-Forwarded-For` value without knowing which proxy wrote it).

Development: leave all three unset. Production: the topology (Cloud Run default URL, Cloudflare in front, or a Google
load balancer) determines the correct values; this is **deployment-specific verification, deferred** - see
`docs/PRODUCTION_READINESS.md`.

Diagnostic: `GET /api/admin/system/client-ip` (admin only) returns what the resolver sees for the request
(`resolvedClientIp`, `peerAddress`, `peerIsTrustedProxy`, configured header/hops, `source`, raw `X-Forwarded-For`,
`CF-Connecting-IP`, `True-Client-IP`). No secrets.

Verification procedure for the real topology (staging, **not yet done - deployment verification pending**):
1. Deploy staging with no `CLIENT_IP_*`; call the endpoint from a known IP and read the header values.
2. Send a request with forged `X-Forwarded-For: 1.2.3.4` and `CF-Connecting-IP: 1.2.3.4`; the header you will trust
   must still show your real IP.
3. Set `CLIENT_IP_HEADER=<that header>` (or `CLIENT_IP_TRUSTED_HOPS=<n>`), redeploy, confirm `source` is the header,
   `resolvedClientIp` is your IP, forged values are ignored, and two networks get independent buckets.
IP-based limits are not considered production-verified until this has been done on staging.

## OTP guessing maths
6-digit code drawn from 100000-999999: N = 900,000 values (19.8 bits). Each OTP allows 5 guesses (atomic; 40
concurrent guesses produced exactly 5 comparisons), so P(guess one OTP) = 5/900000 = 5.6e-6. A new OTP deletes the
previous one; expiry 5 min; resend cooldown 60 s per (email, purpose). Per-account issuance caps (keyed by account
hash, so rotating IPs does not multiply them): forgot 5/h, resend 5/h, register 3/h, login 6/h, giving roughly
125-150 OTPs/day worst case. P(success)/day = 1-(1-5.6e-6)^125 = 0.069 % (0.083 % at 150); about 2.1-2.5 % over 30 days
of sustained targeting of one account. Before the login-OTP cap the bound was 1440 OTPs/day = 0.8 %/day.
Options if that is too high: 3 attempts per OTP (0.042 %/day), alert the user after repeated failures, 8-digit codes
(0.0007 %/day, but clients validate exactly 6 digits, so it is a contract change).

## V44 operations
Additive migration (`CREATE TABLE` + `CREATE INDEX`), no data change; old app versions ignore the table. Measured on
PostgreSQL 16: ~355 bytes/row including both indexes (200k rows = 68 MB). Limiter overhead on local PG (no network):
login acquire+release ~42 ms, OTP-verify check ~9 ms; Neon adds network round-trips. Growth is bounded by expiry
sweeping and refusal rollback, but an attacker rotating IPs/e-mails can still create rows within the window (day-tier
rows live 24 h): monitor the row count. Flyway runs at app start, so whichever deployment first starts with V44 applies it; apply it to staging first.
Take a Neon branch/restore point first; manual rollback is `DROP TABLE rate_limit_counters` (only together with
rolling the code back).
