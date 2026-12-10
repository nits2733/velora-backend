# Admin Settings API

Backs the admin dashboard **Settings** page. Everything is ADMIN-only except the profile endpoints, which are the
normal self-service ones (`/api/users/profile`, `/api/auth/password/change`, `/api/auth/logout-all`).

Nulls are omitted from JSON everywhere (global rule), so treat "field missing" as "no value".

## What is real and what is not

| Mockup element | Backend |
|---|---|
| Profile: name, phone, avatar | existing `GET/PUT /api/users/profile`, avatar via the `avatars` upload folder |
| Profile: title, location | **display-only** text (`adminTitle`, `location`). There are no per-title permissions; every admin is a full admin |
| Last login, password last changed | `lastLoginAt`, `passwordChangedAt` on the profile. Only filled from the first sign-in / change **after this shipped** |
| Change password | `POST /api/auth/password/change`. Rules unchanged: **8–100 chars, at least one letter and one digit** (the mockup's "12" is not enforced). Revokes every session |
| Sign out of all devices | `POST /api/auth/logout-all` |
| Critical SLA Alerts toggle | real: see below |
| New Professional Onboarding toggle | real: see below |
| Daily Financial Digest toggle | **not built** (no payments / finance data). Do not render it |
| System status | real probes, no uptime percentage (nothing stores history) |
| Audit log | real, but history starts at deploy and only instrumented actions appear |

## Profile (existing endpoints, extended)

`GET /api/users/profile` now also returns, when known:

```json
{ "lastLoginAt": "2026-12-10T09:12:00Z", "passwordChangedAt": "2026-12-01T10:00:00Z",
  "adminTitle": "Operations Head", "location": "Bengaluru, India" }
```

`adminTitle` / `location` are only ever present for ADMIN accounts. `lastLoginAt` is stamped on a real sign-in
(email + password OTP, Google, admin login) — **not** on a silent token refresh.

`PUT /api/users/profile` accepts `adminTitle` (≤80) and `location` (≤100) in addition to the existing fields. They
are ignored for non-admins. An empty string clears the value; an omitted field is left alone.

## Notification preferences

`GET /api/admin/settings/preferences` → `{ "criticalSlaAlerts": true, "newProfessionalOnboarding": true }`

`PUT /api/admin/settings/preferences` — same shape, **every field optional** (omitted = unchanged). Returns the new state.
Preferences are per admin.

* **criticalSlaAlerts** — a background check (every minute) finds urgent requests still `PENDING_ASSIGNMENT` after the
  SLA window (default 30 min, `urgentSlaMinutes` on `/api/notifications/summary`) and sends each admin one
  `URGENT_SLA_BREACHED` notification ("Urgent request overdue", `relatedBookingId` set). Once per booking, ever. Switch it
  off and *you* no longer get them; other admins still do.
* **newProfessionalOnboarding** — off silences the `PROFESSIONAL_SIGNUP` alert for you.

Every other alert type (cancellations, declines, new requests…) is always delivered.

## System status

`GET /api/admin/system/status`

```json
{
  "checkedAt": "2026-12-10T10:00:00Z",
  "overall": "UP",
  "components": [
    { "key": "api", "name": "API", "status": "UP", "detail": "Serving requests", "since": "2026-12-10T08:00:00Z" },
    { "key": "database", "name": "Database", "status": "UP", "latencyMs": 14, "detail": "Connection pool healthy" },
    { "key": "storage", "name": "Media storage", "status": "WARNING", "latencyMs": 180, "detail": "2 asset cleanup task(s) gave up and need a look" },
    { "key": "notifications", "name": "Notifications", "status": "UNKNOWN", "detail": "No push sent since the server started" }
  ]
}
```

* `status`: `UP`, `WARNING`, `DOWN`, `UNKNOWN` (not configured / nothing to judge from). `overall` is the worst of
  `DOWN` > `WARNING` > `UP`; `UNKNOWN` does not count against it.
* `latencyMs` is how long the probe took; omitted when nothing was probed (api, notifications).
* `since` only on `api`: when this server process started ("up since"). There is **no uptime %**.
* `database`: a real connection ping. `storage`: a real Cloudinary ping (cached ~60 s, so polling is cheap), `WARNING`
  when the asset-cleanup queue has permanently failed tasks, `UNKNOWN` when Cloudinary is not configured.
  `notifications`: what the push sender last actually did (`WARNING` if the last attempt failed).
* Poll at a sensible interval (30–60 s).

## Audit log

`GET /api/admin/audit-log?action=&actorId=&from=&to=&zone=&page=&size=` — newest first, `size` ≤ 50 (default 20).
`from`/`to` are inclusive calendar days (`yyyy-MM-dd`) in `zone` (default UTC). `action` must be a code from the list
below (unknown → 400).

```json
{ "content": [ { "id": 41, "actorId": 1, "actorName": "Asha Admin", "action": "BOOKING_ASSIGNED",
    "actionLabel": "Assigned a professional", "summary": "Assigned professional #7 to booking GRV-12",
    "targetType": "BOOKING", "targetId": 12, "createdAt": "2026-12-10T09:30:00Z" } ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1, "last": true }
```

`GET /api/admin/audit-log/actions` → `[{ "code": "BOOKING_ASSIGNED", "label": "Assigned a professional" }, …]` for the filter dropdown.

`summary` is a short generated sentence built from ids (never free text like cancellation reasons). `actorId` can be
missing if the admin account was later removed; `actorName` is kept.

Recorded actions (only when an **ADMIN** did them, only when they succeeded): `BOOKING_ASSIGNED`, `BOOKING_REASSIGNED`,
`ASSIGNMENT_DECLINE_RECORDED`, `BOOKING_CANCELLED` (admin cancel), `PROFESSIONAL_APPROVAL`, `CUSTOMER_STATUS`,
`CUSTOMER_FLAG`, `CUSTOMER_NOTE`, `CATEGORY_CREATED`, `CATEGORY_UPDATED`, `CATEGORY_DELETED`,
`CATEGORY_PORTFOLIO_REASSIGNED`, `PORTFOLIO_SAVED`, `PORTFOLIO_DELETED`, `PORTFOLIO_STATUS`, `QUOTATION_REMINDER`,
`PASSWORD_CHANGED`, `SESSIONS_REVOKED`, `PROFILE_UPDATED`, `PREFERENCES_UPDATED`.
Anything not listed (e.g. quotation edits by professionals, customer actions) is not in this log.

## Config

| Property | Default | Meaning |
|---|---|---|
| `app.notifications.urgent-sla` | `30m` | the SLA window |
| `app.notifications.sla-alerts-enabled` | `true` | run the overdue sweep |
| `app.notifications.sla-sweep-interval` | `PT1M` | how often it runs |
