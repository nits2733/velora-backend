<div align="center">

# 🏠 Velora Backend

**One platform for every home service — from a full interior-design transformation to a single plumbing fix.**

[![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Neon-4169E1?logo=postgresql&logoColor=white)](https://neon.tech)
[![Flyway](https://img.shields.io/badge/Flyway-migrations-CC0200?logo=flyway&logoColor=white)](https://flywaydb.org/)
[![JWT](https://img.shields.io/badge/Auth-JWT-000000?logo=jsonwebtokens&logoColor=white)](https://jwt.io/)
[![Build](https://img.shields.io/badge/build-Maven-C71A36?logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/status-MVP-2f7a4d)]()

[Quick Start](#-quick-start) • [API Reference](#-api-reference) • [Architecture](#-architecture) • [Domain Model](#-domain-model) • [Design Notes](#-design-notes--extensibility)

</div>

---

## 📖 Overview

Velora supports two customer journeys — **Full Home Services** (a designer-led,
end-to-end interior-design project) and **Individual Services** (a standalone trade
job: painting, plumbing, electrical, carpentry, false ceiling, modular kitchen). Both
share the same account type (`PROFESSIONAL`), the same portfolio model, and the same
booking lifecycle.

Velora is **admin-controlled assignment, not a marketplace** — a customer never
browses, searches, or picks a professional directly. Every booking starts awaiting
assignment; an admin gets a ranked, scored list of candidate professionals
(specialization, portfolio, experience, location, rating, budget fit) and assigns the
pick. The journey looks like:

```mermaid
flowchart LR
    A[Booking] --> B[Quotation] --> C["Project Execution *(future)*"] --> D[Completion] --> E[Review]
```

> 📄 Full scope beyond what's built so far — project execution/scheduling, milestones,
> payments, material procurement — is tracked as later phases. See
> [`IMPLEMENTATION_FLOW.md`](./IMPLEMENTATION_FLOW.md) for exactly what's built vs. not,
> and [`Velora-Whitepaper.html`](./docs/Velora-Whitepaper.html)
> for the full product + architecture writeup (open in a browser, print-to-PDF for a
> shareable document).

## 📱 Frontends

This repo is the **one shared backend** behind three separate frontend apps — one
API, one JWT auth model, one Postgres database, role-scoped by `CUSTOMER`/
`PROFESSIONAL`/`ADMIN`. No per-app backend, API, auth, or database split: see
[Design Notes](#-design-notes--extensibility) for why a modular monolith is the right
call at Velora's current scale.

| App | Repo | Role |
|---|---|---|
| Customer app | `velora-frontend` | `CUSTOMER` |
| Professional app | [`velora-professional-app`](https://github.com/nits2733/velora-professional-app) | `PROFESSIONAL` |
| Admin dashboard | [`velora-admin-dashboard`](https://github.com/nits2733/velora-admin-dashboard) | `ADMIN` |

## 🧰 Tech Stack

| | |
|---|---|
| **Language / Runtime** | Java 21 |
| **Framework** | Spring Boot 3.3 |
| **Security** | Spring Security + JWT (jjwt) — stateless auth, 3 roles: `CUSTOMER`, `PROFESSIONAL`, `ADMIN` |
| **Persistence** | Spring Data JPA + PostgreSQL, hosted on [Neon](https://neon.tech) — no local DB server needed |
| **Migrations** | Flyway — schema owned entirely by version-controlled `.sql` files |
| **Docs** | springdoc-openapi (Swagger UI) |
| **Config** | spring-dotenv — auto-loads `.env` at startup |
| **Build** | Maven |

## 🚀 Quick Start

<table>
<tr><td width="32px" align="center"><b>1</b></td><td>

**Get a Postgres connection.** This project runs against a cloud-hosted **Neon**
instance — no local DB server or Docker required. Create a free project at
[neon.tech](https://neon.tech) (or point at any Postgres 14+ instance you already have)
and grab its connection string.

</td></tr>
<tr><td align="center"><b>2</b></td><td>

**Configure environment.** Copy `.env.example` to `.env` and fill in your real values:

```bash
cp .env.example .env
```

At minimum set:
| Variable | Purpose |
|---|---|
| `DB_URL` | e.g. `jdbc:postgresql://<your-neon-host>/<dbname>?sslmode=require` |
| `DB_USERNAME` / `DB_PASSWORD` | From your Postgres provider |
| `JWT_SECRET` | 32+ bytes; generate with `openssl rand -base64 48` |
| `BREVO_EMAIL` | Your Brevo (Sendinblue) account email |
| `BREVO_SMTP_KEY` | SMTP key generated from Brevo Dashboard (Settings → SMTP & API) |
| `CLOUDINARY_URL` | Cloudinary asset management connection string |

> 📧 **Brevo SMTP Setup (Email OTP & 2FA)**:
> 1. Sign up at [brevo.com](https://brevo.com) (Free plan includes 300 emails/day, no domain verification required for testing).
> 2. Navigate to **Settings → SMTP & API → SMTP tab → Generate SMTP Key**.
> 3. Set `BREVO_EMAIL` to your login email and `BREVO_SMTP_KEY` to the generated key (NOT your account password).
> 4. For production, verify your sending domain in the Brevo dashboard to avoid spam filters.
>
> 🧪 **Local development without email**: under the `local` Spring profile (`-Dspring-boot.run.profiles=local`) `LoggingEmailService` replaces Brevo and prints each OTP to the application log (look for `[LOCAL PROFILE - NO EMAIL SENT]`). It must never be used in a deployed environment; deployments run the default profile and use Brevo.
> 5. HTTPS is mandatory in production to protect credentials and OTP transmission.

> ⚠️ The app **fails fast at startup** if `JWT_SECRET` is missing or too short — this
> is intentional, it must never default silently in a real deployment. `.env` is
> gitignored and loaded automatically via `spring-dotenv`; nothing to `export` manually.

</td></tr>
<tr><td align="center"><b>3</b></td><td>

**Run it.**

```bash
mvn spring-boot:run
```

Or, for local development conveniences (a safe placeholder JWT secret so you don't
have to generate one immediately, plus verbose SQL logging):

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Flyway applies every migration in `src/main/resources/db/migration/` automatically on
startup, in order (`V1` through the latest — see [Database Migrations](#-database-migrations)).

</td></tr>
<tr><td align="center"><b>4</b></td><td>

**Explore the API.**

| Resource | URL |
|---|---|
| 📘 Swagger UI | http://localhost:8080/swagger-ui/index.html |
| 📄 OpenAPI JSON | http://localhost:8080/v3/api-docs |
| ❤️ Health check | http://localhost:8080/actuator/health |

</td></tr>
<tr><td align="center"><b>5</b></td><td>

**Log in as a seeded account** — no need to register anything to start exploring:

| Account | Email | Password | Role |
|---|---|---|---|
| Demo professional | `designer@velora.com` | `Designer@123` | `PROFESSIONAL` |
| Bootstrap admin | `admin@velora.com` | `Admin@123` | `ADMIN` |

<details>
<summary>Why the demo account's email still says "designer"</summary>
<br>

Its email/password were seeded before the `DESIGNER`→`PROFESSIONAL` rename — only its
`role` column changed, not its login credentials.
</details>

There's no self-registration path for admin accounts (`AuthService.register` blocks it
unconditionally) — the seeded account above is currently the only way to reach any
`/api/bookings/{id}/assign` or `/recommendations` endpoint.

</td></tr>
</table>

## ✅ Running Tests

```bash
mvn test
```

<details>
<summary><b>What's covered</b></summary>
<br>

**Service tests** (JUnit 5 + Mockito + AssertJ) cover the business rules: JWT
issuance/validation, auth registration rules (duplicate email, admin self-registration
blocked, professional profile auto-creation), booking creation/state-transition/ownership
rules (including the Full Home Services vs. Individual Service split and the
assignment-request path), quotation draft/send/accept/reject rules,
professional-matching scoring/ranking/tie-breaking, portfolio-item
upload/edit/delete rules, the professional directory, and review
creation/duplicate-prevention/rating recomputation.

**Web-layer tests** (`@WebMvcTest` + MockMvc + spring-security-test) cover what services
can't see, running against the *real* security chain — actual `SecurityConfig` rules,
actual JWT filter, actual `RestSecurityErrorHandler`:

- which endpoints are genuinely public vs. token-required
- `@PreAuthorize` role guards per endpoint (customer-only, professional-only, admin-only)
- the error contract on the wire: 401/403/404/409/400 bodies all in one `ApiErrorResponse` shape
- bean validation running before any service is reached, reporting every bad field at once
- controller-only logic: page-size clamping, sort-field whitelisting, principal-id plumbing

There is still no test against a real Postgres instance in this environment — repository
queries and migrations are unexercised, so verify against your Neon instance with
`mvn spring-boot:run` before deploying.
</details>

## 🧩 Module Overview

| Module | Responsibility |
|---|---|
| 🔐 Auth | Register (customer/professional only), login, JWT issuance, password hashing (BCrypt) |
| 👤 User | Get/update own profile — customer, or professional (bio/specialization/city/availability/rating) |
| 🧑‍🔧 Professional (admin only) | Directory search, single-profile lookup by id, reviews — used by admin for assignment, never customer-facing |
| 🖼️ Portfolio | Categories (public); work-sample catalog search/detail (admin only, for assignment context); upload/edit/delete (professional, own items only) |
| 📅 Booking | Book a Full Home Services project or an Individual Service request — always starts awaiting Velora assignment, the customer never names a professional |
| 🎯 Professional Matching | Admin-only: rank candidate professionals for an assignment-requested booking |
| 💰 Quotation | Post-consultation itemized estimate: draft → send → customer accepts/rejects |
| ⭐ Review | One rating (1–5) + comment per completed booking; recomputes the professional's aggregate rating |

<details>
<summary><b>Explicitly out of scope so far</b></summary>
<br>

Project execution/scheduling, milestones, payments (Razorpay), Cloudinary image upload (portfolio items accept an image *URL* today, not
a file), Google Maps, refresh tokens, OTP, password reset, and a real
professional-availability calendar (today it's a simple self-toggled flag). Customer
browsing/searching/selecting a professional is intentionally **not** a feature — see
[Design Notes](#-design-notes--extensibility). Vision Studio has no payments or credits.
</details>

## 🏗️ Architecture

```mermaid
flowchart TD
    C["Controller\nHTTP mapping, @PreAuthorize role checks, request validation"] --> M["Mapper\nEntity ⇄ DTO conversion"]
    M --> S["Service\nBusiness rules, state-transition validation, @Transactional"]
    S --> R["Repository\nSpring Data JPA — derived methods & Specification joins only"]
    R --> DB[("PostgreSQL\nhosted on Neon · schema owned by Flyway")]
```

DTOs never expose entities directly; every request flows the same direction, no layer
is ever skipped. **Zero `@Query`/native SQL anywhere** — everything goes through
Spring Data derived query methods or `Specification` joins.

## 🗺️ Domain Model

```mermaid
erDiagram
    USER ||--o| PROFESSIONAL_PROFILE : "has, if role=PROFESSIONAL"
    USER ||--o{ BOOKING : "books (customer)"
    USER ||--o{ BOOKING : "assigned to (professional)"
    USER ||--o{ PORTFOLIO_ITEM : "showcases"
    CATEGORY ||--o{ PORTFOLIO_ITEM : "classifies"
    CATEGORY ||--o{ BOOKING : "classifies"
    PORTFOLIO_ITEM ||--o| INTERIOR_DESIGN_DETAILS : "optional satellite"
    BOOKING |o--o| PORTFOLIO_ITEM : "optionally references"
    BOOKING ||--o| QUOTATION : "gets"
    BOOKING ||--o| REVIEW : "gets, once completed"
```

`PortfolioItem` is generic across every trade; `InteriorDesignDetails` is an optional
1-to-1 satellite carrying `styleTag`/`priceEstimate` — populated only for interior-design
work, so a painter's or plumber's item simply has no row there. See
[Design Notes](#-design-notes--extensibility) for why.

## 📡 API Reference

All endpoints are prefixed `/api`. Protected endpoints require
`Authorization: Bearer <token>`.

<details open>
<summary><b>🔐 Auth &amp; sessions</b></summary>

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | public | Register as CUSTOMER or PROFESSIONAL (ADMIN is rejected) → access + refresh token |
| POST | `/auth/login` | public | Login → access + refresh token |
| POST | `/auth/admin/login` | public | Admin-dashboard login step 1: like `/auth/login` but non-admin accounts get the same `401 Invalid email or password` and **no OTP is sent**. Step 2 is the shared `/auth/verify-login-otp` |
| POST | `/auth/refresh` | public¹ | Exchange a refresh token for a **new pair** — the presented token is revoked (rotation) |
| POST | `/auth/logout` | public¹ | End this session. Idempotent — an unknown or already-revoked token still returns `204` |
| POST | `/auth/logout-all` | **token** | End every session for the current user |
| POST | `/auth/password/forgot` | public | Request a reset token. Always `202`, even for unknown emails (no account enumeration) |
| POST | `/auth/password/reset` | public¹ | Set a new password with a reset token. Single-use; revokes all sessions |
| POST | `/auth/password/change` | **token** | Change your own password (current password required); revokes all sessions |

¹ No `Authorization` header needed — the refresh/reset token in the body *is* the credential.

**Token model:** the access token is a short-lived (15 min default) JWT and cannot be
revoked; the refresh token is long-lived (30 days), opaque, stored only as a SHA-256
digest, and revocable. Clients keep both, call `/auth/refresh` on a `401`, and re-login
only if that fails too.
</details>

<details>
<summary><b>👤 User (authenticated)</b></summary>

| Method | Path | Description |
|---|---|---|
| GET | `/users/profile` | Get own profile (includes professional profile section if PROFESSIONAL; `lastLoginAt`/`passwordChangedAt` when known; ADMIN also `adminTitle`/`location`) |
| PUT | `/users/profile` | Update own profile (partial update, incl. availability toggle; ADMIN may also set display-only `adminTitle`/`location`) |
| DELETE | `/users/me` | Delete own account (required by the app stores). Anonymises the user, ends every session and removes devices, notifications, moodboards and AI-studio jobs; bookings/quotations/reviews are kept for the other party. `409` while the user still has open requests (`PENDING_ASSIGNMENT`/`PENDING`/`CONFIRMED`); admins are refused |
| GET | `/admin/customers?search=&city=&status=&segment=&minSpend=&minBookings=&sortBy=&direction=&page=&size=` | ADMIN | Paged customer list. `search` matches name, email or phone; `city` the customer's latest booking location; `status` ACTIVE/FLAGGED/SUSPENDED; `segment` REPEAT (2+ bookings), HIGH_VALUE (spend ≥ `minSpend`, default 100000) or FLAGGED; `sortBy` createdAt (default)/fullName/bookingCount/totalSpend/lastBookingAt. Each row is the customer object below. Deleted accounts are not listed |
| GET | `/admin/customers?ids=1,2,3` | ADMIN | The same customer objects for up to 50 ids in one call, in request order — for a table of bookings. Unknown ids and non-customers are left out; `400` over 50 ids |
| GET | `/admin/customers/stats?zone=` | ADMIN | `{totalCustomers, newThisMonth, newPrevMonth, activeThisMonth, repeatClients, flaggedCount, suspendedCount}`. "This month" is the calendar month so far in `zone` (default UTC); `newPrevMonth` counts the same number of days from the start of last month. `activeThisMonth` = customers with at least one booking created this month; `repeatClients` = 2+ bookings |
| GET | `/admin/customers/{id}` | ADMIN | One customer: `id, fullName, email, phone?, emailVerified, createdAt, city?, bookingCount, cancellationCount, reviewCount, totalSpend, lastBookingAt?, status, flagged, flagReason?, suspensionReason?, note?, noteUpdatedAt?`. `totalSpend` = sum of ACCEPTED quotation totals on bookings that are not cancelled; `city` = the location of their most recent booking; `status` = SUSPENDED, else FLAGGED, else ACTIVE |
| PUT | `/admin/customers/{id}/note` | ADMIN | Save the admin's private note `{note}` (max 2000; empty clears it) → the customer object |
| PATCH | `/admin/customers/{id}/flag` | ADMIN | `{flagged, reason?}` — mark a customer for review. Purely internal: the customer sees and can do nothing different → the customer object |
| PATCH | `/admin/customers/{id}/status` | ADMIN | `{status: ACTIVE\|SUSPENDED, reason}` (reason required to suspend; `409` if already in that state). A suspended customer cannot sign in (login/OTP/refresh/Google all refuse them), their sessions end and their access token stops working at once; their open bookings are left for an admin to cancel or reassign → the customer object |
| GET | `/admin/quotations?status=&unanswered=&unansweredDays=&search=&professionalId=&customerId=&bookingId=&from=&to=&zone=&sortBy=&direction=&page=&size=` | ADMIN | Paged list of every quotation, one flat row each: `id, bookingId, status, displayStatus, totalAmount, createdAt, sentAt?, viewedAt?, respondedAt?, validUntil?, lastReminderAt?, daysSinceSent?, unanswered, customerId/Name, professionalId/Name, categoryName?, location?, rejectionReason?, notes?`. `status` filters the **display** status: `EXPIRED` is derived (a SENT quotation past its `validUntil`; still SENT in storage, and the customer can still accept it), and `SENT` excludes expired ones. `unanswered=true` keeps SENT quotations waiting at least `unansweredDays` (default 3) days since they were sent. `search` understands `QT-884`, `GRV-2034`, a bare id, or a customer/professional name. `sortBy`: createdAt (default), totalAmount, validUntil, sentAt, or `unansweredFirst` (longest-waiting unanswered first, then newest first). Sent/answered times come from the booking timeline, so quotations that predate it have none |
| GET | `/admin/quotations/stats?from=&to=&zone=&unansweredDays=` | ADMIN | `{from?, to?, totalQuotedValue, quotationCount, avgQuotationValue, acceptanceRate?, acceptanceRatePrev?, unansweredCount, unansweredDays, byStatus{DRAFT,SENT,ACCEPTED,REJECTED,EXPIRED}}`. Value, count and average cover quotations actually offered (everything but DRAFT) created in the window; `acceptanceRate` is a percent: accepted ÷ (accepted + rejected + expired), so ones still waiting are not counted; `acceptanceRatePrev` is the same for the equally long window before (absent without a window). `unansweredCount` is current, not windowed. Give `from` and `to` together or not at all |
| GET | `/admin/quotations/{id}` | ADMIN | The row above plus `lineItems[]` (`description, quantity?, unit?, unitPrice?, amount`), `professionalRating?` and `professionalSpecialization?`. The total is the sum of the line items — no tax is stored, so there is no subtotal/GST split |
| GET | `/admin/reports/overview?from=&to=&zone=&categoryId=&city=&requestType=` | ADMIN | KPI cards (repeat rate, quotation acceptance, avg quotation value, median time-to-assign), each `{value, previous, change?, changePercent?}` against the previous equal-length period, plus the request funnel (cohort) and the time-to-assign buckets — `docs/ADMIN_REPORTS_API.md` |
| GET | `/admin/reports/breakdowns?…&limit=` | ADMIN | Requests by category (rolled up), city and type with percents of `total`, plus cancellations by reason code and by who cancelled |
| GET | `/admin/reports/professionals?…&sortBy=&direction=&page=&size=` | ADMIN | Leaderboard of approved professionals: rating, jobs completed/assigned in the window, completion rate, declines, primary category, city; page wrapper + `totalActiveProfessionals` |
| GET | `/admin/reports/trend`, `/demand-heatmap`, `/quotation-funnel`, `/urgent` | ADMIN | Per-day/week created·completed·cancelled·quoted value; weekday×hour demand; quotation funnel with median hours to decision; urgent vs normal time-to-assign |
| GET | `/admin/reviews?rating=&maxRating=&professionalId=&customerId=&from=&to=&zone=&search=&sortBy=&direction=&page=&size=` | ADMIN | Paged list of every review, one flat row: `id, rating, comment?, createdAt, bookingId, bookingRef (GRV-n), professionalId/Name/Specialization?, customerId/Name`. `maxRating=3` gives low-rated alerts. `search` matches comment, either name, or `GRV-2028` / bare booking id. `sortBy` createdAt (default) or rating. Read-only; details in `docs/ADMIN_REVIEWS_API.md` |
| GET | `/admin/reviews/summary?from=&to=&zone=` | ADMIN | `{total, average?, distribution[5→1], lowRatingCount, positive{days:30,…,percent?}, monthOverMonth{this/previous average+count, change?}}` — see `docs/ADMIN_REVIEWS_API.md` |
| GET | `/admin/settings/preferences` | ADMIN | `{criticalSlaAlerts, newProfessionalOnboarding}` — the signed-in admin's two alert toggles (both default on). Details in `docs/ADMIN_SETTINGS_API.md` |
| PUT | `/admin/settings/preferences` | ADMIN | Same body, any field optional. `criticalSlaAlerts=false` silences the "urgent request overdue" alert; `newProfessionalOnboarding=false` silences the professional sign-up alert (this admin only) |
| GET | `/admin/system/status` | ADMIN | Live `{checkedAt, overall, components[api, database, storage, notifications]}`, each `{status UP/WARNING/DOWN/UNKNOWN, latencyMs?, detail, since?}`. No uptime percentage — nothing records history |
| GET | `/admin/audit-log?action=&actorId=&from=&to=&zone=&page=&size=` | ADMIN | Paged admin actions, newest first: `{id, actorId?, actorName, action, actionLabel, summary, targetType?, targetId?, createdAt}`. History starts at deploy; only instrumented actions appear |
| GET | `/admin/audit-log/actions` | ADMIN | `[{code, label}]` for the filter dropdown |
| GET | `/offers/active` | Public | Live home-banner offers (`[]` when none), `Cache-Control: max-age=60`. See `docs/OFFERS_API.md` |
| GET | `/admin/offers` | ADMIN | Every offer with computed `status` LIVE / SCHEDULED / EXPIRED / OFF |
| POST | `/admin/offers` | ADMIN | Create an offer (`title`, `targetType` required; optional price block `originalPrice`/`price`/`priceLabel`/`footnote`; SERVICE/CATEGORY need an active category id in `targetValue`) |
| PUT | `/admin/offers/{id}` | ADMIN | Omitted field keeps its value, explicit `null` clears a nullable one |
| PATCH | `/admin/offers/{id}/active` | ADMIN | `{ "active": bool }` publish / unpublish |
| DELETE | `/admin/offers/{id}` | ADMIN | Delete; image queued for cleanup |
| POST | `/admin/quotations/{id}/reminder` | ADMIN | Notify the customer that a quotation is waiting for their answer → the quotation. `409` unless it is SENT (an expired one still can be chased); `429` if a reminder was already sent in the last 24 hours |
| GET | `/admin/stats/requests-by-day?from=&to=&zone=` | ADMIN | One row per day for `from..to` inclusive (`yyyy-MM-dd`, at most 180 days): `{date, created, completed, cancelled}`. `completed`/`cancelled` are counted on the day of the transition (from the booking timeline); days are cut in the optional IANA `zone`, default UTC |
| GET | `/admin/stats/summary` | ADMIN | Headline numbers: `avgTimeToAssignMinutes` (request → first assignment, over the last 30 days; reassignments do not count; absent when there is no data), `assignedSampleSize`, `windowDays`, and `avgRating`/`ratingCount` (platform-wide, weighted by each professional's review count; absent before the first review) || GET | `/admin/activity?limit=` | ADMIN | Newest booking events across the platform (default 20, at most 50) from the booking timeline: `{id, bookingId, eventType, fromStatus, toStatus, note, createdAt}` |
| GET | `/notifications?type=&unreadOnly=&urgent=&page=&size=` | any | Optional filters: `type` (repeat/comma list), `unreadOnly`, `urgent` (alerts about urgent bookings). Rows also carry `bookingRef, urgent, categoryName, bookingStatus, slaDueAt?, declineReason?` — see `docs/ADMIN_NOTIFICATIONS_API.md` |
| GET | `/notifications/summary?zone=` | ADMIN | `{unread, urgentAwaitingAssignment, urgentOverdue, urgentSlaMinutes, pendingReassignments, cancellationsToday}` for the admin cards |
| PATCH | `/notifications/read-all` | any | Mark every one of the caller's notifications read → `204` |

**Push notifications.** Every in-app notification is also pushed to the user's registered devices (`POST /notifications/devices`) through the Expo push service, after the transaction commits and off the request thread — a failing push never affects the booking action. Tokens Expo reports as dead are pruned. `PUSH_ENABLED=false` switches delivery off; `EXPO_ACCESS_TOKEN` is only needed if enhanced push security is on in the Expo project.
</details>

<details>
<summary><b>🧑‍🔧 Professionals (admin only)</b></summary>

Customers never browse or select a professional — these exist so an admin can review
candidates while assigning a booking.

| Method | Path | Role | Description |
|---|---|---|---|
| GET | `/professionals?search=&specialization=&city=&availability=&minExperience=&minRating=&approvalStatus=&page=&size=&sortBy=&direction=` | ADMIN | Searchable directory — paginated cards, highest-rated first by default; `minRating` excludes unrated professionals |
| GET | `/professionals/{id}` | ADMIN | Get one professional's profile (adds the bio, `approvalStatus` and `approvalNote`) |
| PATCH | `/professionals/{id}/approval` | ADMIN | Approve, reject or suspend a professional — body `{status: APPROVED|REJECTED|SUSPENDED, reason?}`; a reason is required to reject or suspend, and the professional is notified. Moves: PENDING→APPROVED/REJECTED, APPROVED→SUSPENDED, REJECTED/SUSPENDED→APPROVED; anything else `409`. Suspending does not touch bookings already assigned |
| GET | `/professionals/{id}/reviews?page=&size=` | ADMIN | That professional's reviews, newest first — rating, comment, reviewer name (no booking id) |
</details>

<details open>
<summary><b>🖼️ Portfolio Catalog</b></summary>

| Method | Path | Role | Description |
|---|---|---|---|
| GET | `/explore/designs?category=&style=&search=&sortBy=&page=&size=` | **public** (no token) | Designs for the customer app's Explore pages: **ACTIVE** portfolio items in categories that are switched on, with nothing about professionals or internal tracking. Row: `id, title, summary` (start of the description), `categoryId, categoryName, coverImageUrl, coverAspectRatio` (width ÷ height, to size a masonry tile before the image loads), `badge`, `styleTags[], imageCount, priceEstimate, createdAt`; empty fields omitted. `category` matches that category **and its subcategories**; `style` is repeatable and matches ANY; `search` matches title, description or a style label. `sortBy=curated` (default) is the admin's display order first (lower first; designs without one after), then newest; `newest` is newest first. `size` max 50. Cached briefly and cleared whenever an admin changes a design or category, with `Cache-Control: max-age=120` |
| GET | `/explore/designs/{id}` | **public** | One design: the row's fields plus the whole `images[]` gallery (first is the cover), `description`, and whichever project facts the admin filled in — `areaSqft, projectDuration, roomSize, budgetMin, budgetMax, materials`. `404` for a draft, an unknown id, or a design in a hidden category |
| GET | `/explore/styles` | **public** | Style labels in use on visible designs with how many carry each, most used first — for the style filter |
| GET | `/categories?includeInactive=` | public | The service catalogue, **in display order** (lower `displayOrder` first, then by name), each top-level category with its subcategories. Each carries how the customer app presents it: `icon` (a lower-case Feather icon name such as `droplet`), `blurb`, `scope`, `typicalJobs[]`, `browseGroup`, `displayOrder`, `active`; fields without a value are omitted. Customers get only categories that are switched on (a hidden parent hides its subtree); `includeInactive=true` also returns hidden ones, **for an admin only** (ignored for anyone else) |
| POST | `/categories` | ADMIN | Create a category or subcategory: `name`, `description`, `serviceGroup` (top-level only), `imageUrl`, `parentId`, plus the presentation fields above (`active` defaults to true; `icon` must match `^[a-z0-9-]{1,40}$`; `displayOrder` 0–9999; at most 10 `typicalJobs` of 80 characters) |
| PUT | `/categories/{id}` | ADMIN | Replace a category, same body as create. Omitted `imageUrl` and `active` keep their value; the presentation fields (`displayOrder`, `icon`, `blurb`, `scope`, `browseGroup`, `typicalJobs`) are **cleared when omitted**, so resend them. Hiding a category (`active: false`) removes it, its subcategories and its designs from the customer app without deleting anything, and customers can no longer request it |
| DELETE | `/categories/{id}` | ADMIN | 204; 409 if it has subcategories, bookings, or portfolio items |
| PATCH | `/categories/{id}/image` | ADMIN | Set the category image URL |
| PATCH | `/categories/{id}` | ADMIN | **Partial** update: omitted fields keep their value; send `""` to clear an optional text field (`description`, `imageUrl`, `icon`, `blurb`, `scope`, `browseGroup`), `typicalJobs: []` to clear the list. No re-parenting (use PUT) |
| POST | `/categories/{id}/reassign` | ADMIN | `{targetCategoryId, deleteSource?}` → `{sourceCategoryId, targetCategoryId, movedPortfolioItems, sourceDeleted}`. Moves every portfolio item into the target in one transaction; with `deleteSource` the emptied category is deleted too. 400 same target / different service group, 404 unknown, 409 hidden target or deletion blocked by subcategories/bookings (nothing moves) |
| GET | `/media/cleanup/status` | ADMIN | Cloudinary lifecycle counters `{unattachedUploads, pendingCleanupTasks, failedCleanupTasks}` |
| — | `POST/PUT /portfolio` optional `hotspots[]` / `materialDetails[]` | ADMIN, PROFESSIONAL | Pins on the cover and the material inspector; omitted = kept, `[]` = cleared, a changed cover drops unsent pins. Returned by `GET /explore/designs/{id}`; see `docs/CATALOGUE_API_HANDOFF.md` |
| PATCH | `/portfolio/{id}/status` | ADMIN | `{status: ACTIVE\|DRAFT}` — publish / unpublish without resending the item |
| POST | `/media/upload` | any signed-in (folders `portfolio`, `categories` ADMIN only) | multipart `file` (+ `folder`); JPEG/PNG/WebP ≤ 10 MB, content sniffed; returns `secureUrl`/`secure_url` and `publicId`/`public_id`. Preferred upload API; `POST /uploads` is deprecated (see `docs/CATALOGUE_API_HANDOFF.md`) |
| GET | `/portfolio?category=&search=&style=&professionalId=&status=&page=&size=&sortBy=&direction=` | ADMIN | Paged card grid, one rich row per item: `id, title, categoryName, categoryId, coverImageUrl, priceEstimate?, styleTag?, status, styleTags[], images[], professionalId/Name, bookingRefCount, activeBookingRefCount, createdAt, updatedAt` (the first six fields are the old summary's, unchanged). `style` may be repeated and matches an item carrying ANY of the labels (ignoring case); `search` matches title, description, a style label, or a reference like `PRT-108` / a bare id; `status` is ACTIVE or DRAFT. `sortBy`: createdAt (default), updatedAt, title, priceEstimate, or `mostReferenced` (by booking-reference count, ties newest first) |
| GET | `/portfolio/stats` | ADMIN | `{totalItems, categoryCount, activeBookingRefs, protectedItemCount, avgPriceEstimate?, topStyle?{name,count}, byCategory[{categoryId,name,count}], byStatus{ACTIVE,DRAFT}}` over every item. `activeBookingRefs` = open (not completed/cancelled) bookings that reference an item; `protectedItemCount` = items that cannot be deleted because any booking, in any state, references them |
| GET | `/portfolio/styles` | ADMIN | Every style label in use with its item count, most used first, then a few suggested labels nobody uses yet with count 0 — the options for the style filter and tag picker |
| GET | `/portfolio/{id}` | ADMIN | Full item: everything above plus `description, category, images[], styleTags[], areaSqft?, projectDuration?, roomSize?, budgetMin?, budgetMax?, materials?, bookingRefCount, activeBookingRefCount` |
| POST | `/portfolio` | PROFESSIONAL, ADMIN | Create an item. The professional is optional: an admin may name one with `?professionalId=` or leave it off (the item then has no professional; `professionalId`/`professionalName` are omitted from responses). Only `title` and `categoryId` are required, so a DRAFT may be incomplete and a painter needs no style or price; whether an ACTIVE showcase must have images, a style and a price is the form's rule, not the API's. Body: `title, description, categoryId, status (ACTIVE default | DRAFT), images[] (max 10, first is the cover), styleTags[] (max 10, first is the primary style), priceEstimate, areaSqft, projectDuration, roomSize, budgetMin, budgetMax (min ≤ max), materials, displayOrder (0–9999, the curated order in the customer app), badge (max 40, a short label drawn on the image), coverAspectRatio (0.1–10, the cover width ÷ height; the form can read it from the picked file)`\| DRAFT), images[] (max 10, first is the cover), styleTags[] (max 10, first is the primary style), priceEstimate, areaSqft, projectDuration, roomSize, budgetMin, budgetMax (min ≤ max), materials`. The older single `coverImageUrl` / `styleTag` still work and are used only when the matching list is omitted. Upload each image first with `POST /uploads?purpose=PORTFOLIO_IMAGE` (JPEG/PNG/WebP, 10 MB) and send the returned URLs. A DRAFT is ignored when matching professionals to bookings |
| PUT | `/portfolio/{id}` | PROFESSIONAL (owner), ADMIN (any) | Replace one of your own items (same body as create; only `status` is kept when omitted). For an admin, `?professionalId=` is part of the replacement: resend it to keep the professional, change it to credit someone else, omit it to remove it. A professional cannot edit or delete an item that has no professional — full replacement, not a patch; omitting both `styleTag` and `priceEstimate` drops an existing `InteriorDesignDetails` satellite |
| DELETE | `/portfolio/{id}` | PROFESSIONAL (owner), ADMIN (any) | Delete one of your own items → `204`; refused with `409` while any booking still references it |
</details>

<details open>
<summary><b>📅 Bookings (authenticated)</b></summary>

| Method | Path | Role | Description |
|---|---|---|---|
| POST | `/bookings` | CUSTOMER | Create a booking — optional `portfolioItemId` is the design the customer picked in Explore (it must be ACTIVE; the admin sees it on the request, and it counts toward the design's reference counts); a hidden service is refused with `400`; `requestType` FULL_HOME_PROJECT or INDIVIDUAL_SERVICE; always starts `PENDING_ASSIGNMENT`, Velora (an admin) always assigns the professional. `notes` holds the customer’s project brief (up to 4000 characters); optional `urgent` flags a time-sensitive request (it orders the admin queue and promises no response time). The customer gets a “Request received” notification and every admin a “new request to assign” one |
| GET | `/bookings?page=&size=` | any | Own bookings (customer: booked; professional: assigned). **ADMIN sees every booking**, urgent first then newest, and may filter by repeatable `status`, `requestType`, `categoryId` (incl. its sub-categories), `city`, `urgent`, `assigned`, `professionalId`, `customerId`, `from`/`to` (`yyyy-MM-dd`, inclusive) and `q` (booking id, customer or professional name, customer email, booking location/city) |
| GET | `/bookings/counts` | any | Per-status totals for tab badges — the caller's own; for an ADMIN the whole platform's, plus how many sent quotations await an answer |
| GET | `/bookings/{id}` | participant | Booking detail |
| PATCH | `/bookings/{id}/cancel` | CUSTOMER (owner), ADMIN | Cancel a PENDING_ASSIGNMENT/PENDING/CONFIRMED booking; an admin cancels on the customer's behalf and the customer and professional are notified. Optional `reasonCode` (PRICE_MISMATCH, CUSTOMER_RESCHEDULED, TECH_UNAVAILABLE, DUPLICATE, OTHER; default OTHER) feeds the Reports cancellation breakdown |
| PATCH | `/bookings/{id}/status` | PROFESSIONAL (assigned) | PENDING→CONFIRMED/CANCELLED, CONFIRMED→COMPLETED/CANCELLED |
| GET | `/bookings/awaiting-assignment?page=&size=` | ADMIN | Admin work queue — bookings still awaiting a professional, urgent first and then oldest first |
| GET | `/bookings/{id}/recommendations` | ADMIN | Ranked candidate professionals for a booking awaiting assignment (or `PENDING`, for reassignment — the current professional is left out). Each carries `score`, a `breakdown` (specialization 30, portfolio 20, experience 15, location 15, rating 15, budgetFit 5) and `activeBookings` |
| PATCH | `/bookings/{id}/assign` | ADMIN | Assign a professional to a booking awaiting assignment |
| POST | `/bookings/{id}/assignment-declines` | ADMIN | Record that the assigned professional turned the job down (`{reason}` required): only while `PENDING`; booking returns to `PENDING_ASSIGNMENT` with no professional, admins get an `ASSIGNMENT_DECLINED` alert, nobody else is told. Re-assign with `/assign` |
| GET | `/bookings/{id}/assignment-declines` | ADMIN | Decline history for the booking, newest first |
| PATCH | `/bookings/{id}/reassign` | ADMIN | Swap the professional while the booking is still `PENDING` (they have not accepted yet) — `409` after that. Body `{professionalId, reason?}`; the old professional, new professional and customer are notified |
</details>

<details>
<summary><b>💰 Quotations (authenticated, nested under a booking)</b></summary>

| Method | Path | Role | Description |
|---|---|---|---|
| PUT | `/bookings/{bookingId}/quotation` | PROFESSIONAL (assigned) | Create/replace a draft quotation |
| POST | `/bookings/{bookingId}/quotation/send` | PROFESSIONAL (assigned) | Send the draft to the customer |
| GET | `/bookings/{bookingId}/quotation` | participant, ADMIN | Get the quotation (the customer's first open is recorded as `viewedAt`). An admin reads any quotation, drafts included (a customer never sees a draft) |
| PATCH | `/bookings/{bookingId}/quotation/accept` | CUSTOMER (owner) | Accept a sent quotation |
| PATCH | `/bookings/{bookingId}/quotation/reject` | CUSTOMER (owner) | Reject a sent quotation |
</details>

<details>
<summary><b>⭐ Reviews (authenticated, nested under a booking)</b></summary>

| Method | Path | Role | Description |
|---|---|---|---|
| GET | `/bookings/{bookingId}/review` | ADMIN | The review left for a booking → `{id, bookingId, rating, comment, createdAt}`; `404` when there is none yet |
| POST | `/bookings/{bookingId}/review` | CUSTOMER (owner) | Leave a 1–5 rating + comment (only once, only after COMPLETED) |
</details>

<details>
<summary><b>🪄 Vision Studio (CUSTOMER)</b></summary>

| Method | Path | Role | Description |
|---|---|---|---|
| POST | `/api/vision/transform` | CUSTOMER | Multipart `image` plus either structured preferences (`roomType`, `style`, `preservation` required; optional `colorPalette`, `customColorDescription`, `budgetTier`, repeatable `features`, `additionalInstructions`) or the legacy `stylePrompt` (max 300). Full contract: [docs/vision-api-contract.md](docs/vision-api-contract.md). Returns **202** `{id, status: PROCESSING}`; an identical request (legacy or structured) within 60s returns the existing PROCESSING/COMPLETED job (poll for the result; FAILED jobs never block); 400 on validation; 429 after the rolling-24h limit (FAILED jobs do not count) or with 2 jobs already in flight; 503 (`VisionUnavailableException`) if the worker queue (5) is full or too many images are being preprocessed at once (retry later). Vision accepts only real JPEG/PNG bytes (WebP is 400 "Only JPEG and PNG photos are supported.") even though the generic media validation message still lists WebP for other endpoints |
| GET | `/api/vision/transform/{id}` | CUSTOMER (owner) | Poll the job: `PROCESSING`, `COMPLETED` (with `resultImageUrl`) or `FAILED` (with a generic `error`). 404 for unknown or foreign ids |
</details>

## ⚙️ Environment Variables

See `.env.example` for the full list: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
`DB_POOL_SIZE`, `JWT_SECRET` (required, 32+ bytes), `JWT_EXPIRATION_MS` (access token,
default 15m), `REFRESH_TOKEN_TTL` (default `30d`), `PASSWORD_RESET_TTL` (default `30m`),
`CORS_ALLOWED_ORIGINS`, `PORT`.

**Vision Studio:** `STABILITY_API_KEY` (blank = jobs fail safely, startup is unaffected),
`VISION_API_URL`, `VISION_ENGINE`, `VISION_DAILY_LIMIT` (default 5), `VISION_IMAGE_STRENGTH`
(0.35), `VISION_STALE_AFTER` (20m), `VISION_TIMEOUT` (60s), `VISION_STYLE_PREFIX`,
`VISION_NEGATIVE_PROMPT_ENABLED` (true), `VISION_DUPLICATE_WINDOW` (60s), image preprocessing `VISION_MIN_SHORT_SIDE` (512), `VISION_TARGET_PIXELS` (1000000), `VISION_MAX_INPUT_PIXELS` (40000000), `VISION_JPEG_QUALITY` (0.92), `VISION_PREPROCESS_CONCURRENCY` (2), `VISION_PREPROCESS_WAIT` (5s), and the placeholder (uncalibrated)
preservation strengths `VISION_STRENGTH_PRESERVE_ORIGINAL` (0.30), `VISION_STRENGTH_BALANCED` (0.50), `VISION_STRENGTH_CREATIVE` (0.70).

> **Deployment note:** on the small (512 MB) instance a JVM setting such as `-XX:MaxRAMPercentage=70` is recommended (the Dockerfile and render.yaml are not changed).
>
> **Quality status:** uploads (jpeg/png) are normalised to a ~1MP metadata-free JPEG (real JPEG/PNG bytes only, whatever the declared type; WebP is rejected with 400; min shorter side 512px; EXIF, GPS and ICC dropped; CMYK unsupported; applies to legacy requests too; 503 if too many images are being preprocessed), the provider seed is deterministic per request (an identical request after the 60s window returns the same image), and prompt wording and strengths are UNCALIBRATED hypotheses pending real-image evaluation; no quality improvement is claimed.
>
> ⚠️ **Partly verified provider.** One real call confirmed the request shape is accepted; strength semantics and `negative_prompt` support are still unverified. `StabilityAiVisionProvider` was written without fully checking
> Stability AI's current API; its request/response format must be verified against their docs
> and one real call before shipping. Vision Studio has no payments or credits, only the daily limit.
> ⚠️ **V21 is a reconstructed migration.** The Neon database has an applied V21 (`project execution tracking`, recorded checksum `-1737817665`) whose original file was never committed; `V21__project_execution_tracking.sql` is a reconstruction (equivalent schema, different checksum). `ignore-migration-patterns: *:missing` has been removed, so Flyway validation on the shared Neon DB fails with a checksum mismatch until a one-time, owner-approved `flyway repair` is run (see `.claude/V21_PRODUCTION_REPAIR_PLAN.md` and `V21_RECOVERY.md` in the Customer-Website workspace). Fresh databases are unaffected. Do not deploy this commit before that repair. If a local `.env` still sets `SPRING_FLYWAY_IGNORE_MIGRATION_PATTERNS=*:missing`, remove it.

> ⚠️ **Password reset delivery is not wired up.** `PasswordResetNotifier` currently has
> one implementation, `LoggingPasswordResetNotifier`, which writes the reset token to the
> application log so the flow is usable in development. Before production, add a bean that
> emails it — everything else about the flow (hashing, expiry, single use, session
> revocation) is already in place and won't change.

## 🧬 Database Migrations

`ddl-auto: validate` — the schema is owned entirely by Flyway migrations in
`src/main/resources/db/migration/`, never by Hibernate auto-DDL. Migrations already
applied are **never edited** — every change, including fixing a mistake in a previous
migration, is a new `V{n}__description.sql` file.

| # | Migration | What it does |
|---|---|---|
| V1 | `init_schema.sql` | Creates `users`, `designer_profiles`, `categories`, `designs`, `bookings` (original names, since renamed — see V7/V8) |
| V2 | `seed_data.sql` | Seeds categories, a demo designer account + profile, sample designs |
| V3 | `quotations.sql` | Adds `quotations` + `quotation_line_items` |
| V4 | `admin_and_designer_assignment.sql` | Adds `ADMIN` role, makes `bookings.designer_id` nullable, adds `PENDING_ASSIGNMENT` status, seeds a bootstrap admin account |
| V5 | `ratings_and_availability.sql` | Adds `reviews`; adds availability/rating columns to `designer_profiles`; adds category/style/budget/location columns to `bookings` for matching |
| V6 | `widen_review_rating_column.sql` | Fixes a `SMALLINT`/`INTEGER` column-type mismatch found in V5 at first boot |
| V7 | `rename_designer_to_professional_and_add_request_types.sql` | Renames role `DESIGNER`→`PROFESSIONAL`, `designer_profiles`→`professional_profiles`, every `designer_id` column→`professional_id`; adds `bookings.request_type` and `categories.service_group`; seeds the six Individual Service trade categories |
| V8 | `generalize_design_to_portfolio_item.sql` | Renames `designs`→`portfolio_items`, `bookings.design_id`→`portfolio_item_id`; splits `style_tag`/`price_estimate` into a new optional `interior_design_details` satellite table |

| V24 | `category_hierarchy.sql` | Adds `categories.parent_id` (self-FK, two-level taxonomy); replaces `UNIQUE(name)` with `UNIQUE(parent_id, name)` plus a partial unique index on `name WHERE parent_id IS NULL`. Schema only: subcategory seed content is still pending the product doc |
| V36 | `cloudinary_public_ids_and_cleanup_queue.sql` | Adds nullable `image_public_id` to `categories`, `portfolio_item_images` and `cover_image_public_id` to `portfolio_items` (backfilled only from this app's own `res.cloudinary.com/.../velora/...` URLs); adds the `cloudinary_cleanup_tasks` outbox (unique `public_id`) |
| V37 | `cloudinary_upload_tracking.sql` | Adds `cloudinary_uploads`: admin uploads awaiting attachment to a record or expiry |
| V38 | `design_hotspots_and_material_details.sql` | Adds `portfolio_item_hotspots` (pins on the cover, x/y as 0..1 fractions) and `portfolio_item_material_details` (material & finish inspector), both ordered child tables |
| V39 | `admin_alerts_and_assignment_declines.sql` | Adds `booking_assignment_declines` (admin-recorded declines, admin-only), `notifications.decline_reason` and an index on `(recipient_id, type, created_at)` |
| V40 | `reports_city_cancellation_codes_indexes.sql` | Adds `bookings.city` (backfilled from `location`), `bookings.cancellation_reason_code` + `cancelled_by` (old cancelled rows `UNKNOWN`), and indexes for the report scans |
| V41 | `admin_settings_audit_log.sql` | `users.last_login_at` + `password_changed_at`; `admin_settings` satellite (display title/location + the two alert toggles); `admin_audit_log`; `bookings.sla_alert_sent_at` |
| V42 | `offers.sql` | `offers` table for the customer-app home banner (target type/value, schedule window, on/off switch, sort order, Cloudinary image + public id) |
| V43 | `offer_pricing.sql` | Optional price block on `offers`: `original_price`, `price`, `price_label`, `footnote` |

## 💡 Design Notes / Extensibility

> **`PortfolioItem` + optional `InteriorDesignDetails`, not one flat table.**
> A work sample is generic across every trade (`title`, `description`, `category`,
> `coverImageUrl`) — a painter's before/after photo and an interior designer's concept
> board are the same shape at that level. Only interior design work has a structured
> `styleTag`/`priceEstimate` worth filtering and sorting on, so those two fields live
> in a separate, optional 1-to-1 `InteriorDesignDetails` row instead of on
> `PortfolioItem` itself. This mirrors the same shape already used for `User` +
> optional `ProfessionalProfile`, rather than introducing a generic JSON metadata blob
> (which would break this codebase's zero-`@Query`, fully-typed-and-filterable
> convention) or JPA inheritance (more complexity than the domain currently needs).

- A professional can upload their own portfolio items (`POST /portfolio`) — but
  there's still no update/delete endpoint yet, so a mis-entered item can't be
  corrected or removed via the API today.
- Portfolio images are plain URL strings (`cover_image_url`) for now — swap for a
  Cloudinary-backed upload flow later without changing `PortfolioItem`'s public shape.
- Portfolio items are never directly purchasable — a booking only optionally
  *references* one for context; the priced artifact is always the `Quotation` created
  after a consultation, never the catalog entry itself.
- Professional "availability" is a self-managed on/off flag today, not a real
  scheduling calendar — `ProfessionalMatchingService` just filters on it. A future
  calendar can replace the stored flag with a computed one without changing how
  matching consumes it.
- **Roadmap idea — supervisor role for Full Home Project execution.** Today a Full
  Home Project has one professional end to end. Once project execution/milestones are
  built, execution should hand off to a dedicated **supervisor** — separate from the
  designer who owns the creative/consultation side — who coordinates the trade
  professionals on site and is the customer's point of contact during execution. Same
  person can play both roles, but modeling them separately lets a designer's projects
  draw from a shared pool of supervisors. Likely shape: an optional
  `Booking.supervisor` reference (still a `PROFESSIONAL`, not a new role) assigned once
  the booking reaches `CONFIRMED`.

**Professional approval.** A new professional signs up `PENDING` (every admin gets a `PROFESSIONAL_SIGNUP` notification) and stays out of assignment until an admin approves them: `/recommendations` leaves them out and `assign`/`reassign` refuse them with `409`. They can still sign in, edit their profile and upload portfolio work; `GET /users/profile` shows `professionalProfile.approvalStatus` (and the reason when rejected or suspended) so the professional app can show where they stand. Professionals that existed before the flow were migrated to `APPROVED` (V30).

**Professional matching score — deterministic, out of 100:**

| Factor | Points |
|---|---:|
| Specialization / category match | 30 |
| Portfolio evidence (category 10, any work under the same root category or its subcategories + style 10) | 20 |
| Experience (capped at 10 years) | 15 |
| Location match | 15 |
| Rating (unrated professionals get a neutral 3.0/5, not zero) | 15 |
| Budget fit | 5 |

No ML, no external scoring service — and it always produces a **ranked list an admin
confirms**, never a silent auto-assignment.

- JWT is access-token-only (no refresh token) — expiry is deliberately
  short-lived-friendly via `JWT_EXPIRATION_MS`; refresh-token rotation is a later phase.
- All list endpoints are paginated (`page`, `size`, capped at 50) from day one to avoid
  an unpaginated endpoint becoming a breaking change later.

---

<div align="center">

📄 [`IMPLEMENTATION_FLOW.md`](./IMPLEMENTATION_FLOW.md) — full code-level walkthrough of every layer
&nbsp;•&nbsp;
🧭 [Flow diagrams](./IMPLEMENTATION_FLOW.md#27-appendix-end-to-end-flow-diagrams-no-code) — every request flow as a no-code decision tree
&nbsp;•&nbsp;
📘 [`Velora-Whitepaper.html`](./docs/Velora-Whitepaper.html) — product + architecture whitepaper (print-to-PDF)
&nbsp;•&nbsp;
🔌 [`Velora-ThirdParty-Setup.pdf`](./docs/Velora-ThirdParty-Setup.pdf) — third-party services to set up, and how

</div>
