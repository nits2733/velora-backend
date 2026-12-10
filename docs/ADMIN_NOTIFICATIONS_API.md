# Admin notifications API

For the admin Notifications page. Everything below is additive; existing fields and endpoints are unchanged.

## How declines work (product rule)
Professionals never accept or reject work in the app: Velora assigns, they do the job. If an assigned professional turns it
down (usually by phone) **the admin records it**. The professional and the customer are never told; the customer's booking
simply goes back to "awaiting assignment".

`POST /api/bookings/{id}/assignment-declines` (ADMIN) body `{"reason": "…"}` (required, ≤ 500)
* Only while the booking is `PENDING` with a professional (assigned, not yet accepted). Otherwise `409`. Blank reason `400`.
* Effect: professional cleared, status → `PENDING_ASSIGNMENT`, a history row is stored, every admin gets an
  `ASSIGNMENT_DECLINED` notification carrying `declineReason`. No customer/professional notification, no timeline event.
* Returns the booking. **"Reassign Now" = the existing `PATCH /api/bookings/{id}/assign`** (the booking is awaiting assignment again).

`GET /api/bookings/{id}/assignment-declines` (ADMIN) → `[{id, bookingId, professionalId, professionalName, reason, recordedById, recordedByName, createdAt}]`, newest first.

## `GET /api/notifications`
New optional filters (the caller's own notifications, newest first, paged as before):
* `type` — repeat or comma-separate: `type=BOOKING_NEW_REQUEST,BOOKING_ASSIGNED`. Unknown value → 400.
* `unreadOnly=true`
* `urgent=true` — only alerts about urgent bookings.

Suggested tabs: **Unread** `unreadOnly=true` · **Urgent** `urgent=true` · **Assignments** `type=BOOKING_NEW_REQUEST,BOOKING_ASSIGNED,ASSIGNMENT_DECLINED` · **Cancellations** `type=BOOKING_CANCELLED`.

New fields on every row (read from the booking at request time; null/false when the alert has no booking):
`bookingRef` ("GRV-8492"), `urgent`, `categoryName`, `bookingStatus`, `slaDueAt`, `declineReason`.
* `slaDueAt` is set only for an **urgent booking still waiting for a professional** (`PENDING_ASSIGNMENT`): booking created time + the dispatch window. Countdown = `slaDueAt − now`; null means no countdown.
* `declineReason` only on `ASSIGNMENT_DECLINED`.

New notification types / alerts to admins:
* `ASSIGNMENT_DECLINED` — "Vikram Nair declined HVAC", body "Reassignment required for <customer>'s request.", `declineReason` has what the admin recorded.
* `BOOKING_CANCELLED` — now also sent to every admin when a **customer** cancels ("Customer cancelled Plumbing", body names the customer and the reason). Not sent when an admin cancels.
There is no refund text: payments are not built, so nothing is promised about refunds.

## `GET /api/notifications/summary?zone=Asia/Kolkata` (ADMIN)
```
{ unread, urgentAwaitingAssignment, urgentOverdue, urgentSlaMinutes, pendingReassignments, cancellationsToday }
```
* `unread` — the admin's unread notifications.
* `urgentAwaitingAssignment` — urgent bookings still without a professional; `urgentOverdue` — of those, older than the window.
* `urgentSlaMinutes` — the window (default **30**, set `app.notifications.urgent-sla`, e.g. `PT45M`). This is a configurable default, not a business rule anyone signed off: confirm it.
* `pendingReassignments` — bookings back in the pool after a recorded decline and not assigned again.
* `cancellationsToday` — this admin's cancellation alerts created today in `zone` (default UTC).

## Not built
Alert settings/preferences (no model). Excluding a professional who already declined from the recommendations list (they can still be ranked; use `GET …/assignment-declines` to see who declined).

Schema: `V39` adds `booking_assignment_declines`, `notifications.decline_reason`, and an index on `(recipient_id, type, created_at)`.
