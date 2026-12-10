# Admin reports API

For the Reports & Analytics page. All read-only, ADMIN only (401 / 403 otherwise). Cached for 60 seconds per parameter set.

## Common parameters
| Param | Meaning |
|---|---|
| `from`, `to` | inclusive dates `yyyy-MM-dd`, both or neither. Neither = the last 30 days ending today in `zone`. More than 366 days, `to` before `from`, or only one of them → 400 |
| `zone` | IANA zone, default `UTC` (the dashboard sends `Asia/Kolkata`). Unknown → 400 |
| `categoryId` | a top-level category includes its sub-categories |
| `city` | normalized city name, case-insensitive; `Unknown` = bookings with no recognised city |
| `requestType` | `FULL_HOME_PROJECT` or `INDIVIDUAL_SERVICE`; anything else → 400 |

The previous period is the window of the same length immediately before `from` (`previousFrom`/`previousTo` in the overview).
Every section of a request is cut from the same window and filter, so the funnel total, the category total and the city total agree.
Nulls are omitted from the JSON, except a KPI's `value` and `previous`, which are present and `null` when there is no data.

## `GET /api/admin/reports/overview`
```
{ from, to, previousFrom, previousTo,
  kpis: { customerRepeatRate | quotationAcceptanceRate | avgQuotationValue | medianTimeToAssignMinutes:
          { value, previous, change?, changePercent?, sampleSize? } },
  funnel: { submitted, assigned, confirmed, completed, assignedPercent?, confirmedPercent?, completedPercent?, overallConversionPercent? },
  timeToAssign: { sampleSize, buckets: [{key, label, count, percent?}] } }   // LT_15, 15_30, 30_60, 60_120, GT_120
```
`change` = value − previous (percentage points for the two rates), `changePercent` = relative change; both absent when either side has no data (or previous is 0).

Definitions:
* **Funnel** is a cohort: bookings *created* in the window and how far each got, whenever that happened. Reaching a later stage counts as reaching the earlier ones (a completed booking is also confirmed and assigned). Percents are of `submitted`. Cancelled bookings stay in `submitted`.
* **Time to assign** = booking created → *first* `ASSIGNED` event; reassignments and recorded declines do not reset it. The median is over bookings that have such an event, so `sampleSize` can be lower than `funnel.assigned` for old bookings that predate the timeline. Buckets: <15, 15–30, 30–60, 60–120, ≥120 minutes.
* **Repeat rate** = of the customers who requested in the window, the share who had at least one request before it (any category/city).
* **Acceptance rate** = accepted ÷ (accepted + rejected + expired) of quotations *sent* in the window. Expired = still `SENT` past `validUntil`. **Average quotation value** = mean total of quotations sent in the window.

## `GET /api/admin/reports/breakdowns` (+ `limit`, default 6, max 20)
```
{ total, byCategory: [{categoryId?, name, count, percent}], byCity: [{city, count, percent}],
  byType: { FULL_HOME_PROJECT: {count, percent}, INDIVIDUAL_SERVICE: {count, percent} },
  cancellations: { total, byReason: [{code, count, percent}], byCancelledBy: { CUSTOMER, ADMIN } } }
```
`total` = bookings created in the window; the percents are of it, so category, city and type rows add up to 100. Sub-categories roll up to their parent. Rows beyond `limit` fold into one `Other` row (`categoryId` absent); bookings without a category are `Uncategorised`, without a city `Unknown`.
`cancellations` are the ones that **happened in the window** (cancel time from the timeline), not of the bookings created in it; its percents are of `cancellations.total`. Codes: `PRICE_MISMATCH, CUSTOMER_RESCHEDULED, TECH_UNAVAILABLE, DUPLICATE, OTHER`, and `UNKNOWN` for cancellations made before codes existed.

## `GET /api/admin/reports/professionals` (+ `sortBy`, `direction`, `page`, `size` ≤ 100)
Returns `{content, page, size, totalElements, totalPages, last, totalActiveProfessionals}`; `totalActiveProfessionals` is every approved, non-suspended professional whatever the filters.
Row: `{professionalId, name, primaryCategory?, city?, rating?, ratingCount, jobsCompleted, jobsAssigned, completionRate?, declineCount}`.
* `sortBy`: `rating` (default), `completionRate`, `jobsCompleted`. Missing ratings / rates always sort last.
* `rating` is the all-time profile average. `jobsCompleted` = bookings completed in the window; `jobsAssigned` = bookings assigned in the window **plus** assignments the professional declined in it (admin-recorded). `completionRate` = completed ÷ assigned, capped at 100, absent when nothing was assigned.
* `primaryCategory` = top-level category of most completed jobs in the window, else most assigned, else the profile's specialization.
* Filters: `city` matches the professional's profile city; `categoryId` keeps professionals with at least one job in that category in the window (and then `declineCount` is shown but not added to `jobsAssigned`).
* Limitation: a job is attributed to the professional currently on the booking. A booking assigned to A and then reassigned to B counts for B only.

## Tier 2 (same common parameters)
* `GET /api/admin/reports/trend` → `{granularity: DAY|WEEK, points: [{date, created, completed, cancelled, quotedValue}]}`. Daily up to 60 days, weekly (Monday) beyond; zeros included. `quotedValue` = total of quotations sent that day/week.
* `GET /api/admin/reports/demand-heatmap` → `{total, max, rows: [{weekday: "Monday".., hours: [24 counts]}]}` of requests created, in `zone`.
* `GET /api/admin/reports/quotation-funnel` → `{sent, viewed, accepted, rejected, expired, awaiting, acceptanceRate?, medianHoursToDecision?, decisionSampleSize}`.
* `GET /api/admin/reports/urgent` → `{total, urgentCount, urgentPercent?, urgent: {count, assignedCount, medianTimeToAssignMinutes?}, normal: {…}}`.
* Ratings trend: use `GET /api/admin/reviews/summary`. Server-side CSV: not built (the dashboard exports what it loaded).

## Schema / write-side changes (V40)
* `bookings.city` — filled on create from an optional `city` in `POST /api/bookings`, else derived from `location` against a fixed city list (`CityResolver`: Bengaluru, Mumbai, Delhi NCR, Pune, Hyderabad, Chennai, Kolkata, Ahmedabad, Jaipur, Lucknow, Chandigarh, Kochi, Indore). Existing rows were backfilled the same way; unmatched stay null (`Unknown`). Another spelling or city needs adding to the list.
* `bookings.cancellation_reason_code` + `cancelled_by` — `PATCH /api/bookings/{id}/cancel` accepts an optional `reasonCode` next to `reason`. No code → `OTHER`; `UNKNOWN` is rejected (400). `cancelled_by` is set from who called it. Old cancelled rows: `UNKNOWN`, with `cancelled_by` read from the timeline.
* `GET /api/admin/bookings?city=` now also matches the normalized city, so report rows can link to the filtered Requests list.
* The customer app needs a reason picker to send `reasonCode`; until then every customer cancellation counts as `OTHER`.
* Indexes: `bookings(created_at)`, `booking_timeline_events(event_type, created_at)`, `quotations(created_at)`.
