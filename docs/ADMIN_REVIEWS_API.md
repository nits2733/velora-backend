# Admin reviews API

Read-only, ADMIN only (401 without a token, 403 for other roles). No schema change. No "handled/resolved" flag, no reply or hide.

## `GET /api/admin/reviews`
Paged list (`page`, `size` ≤ 50, default 20). Filters (all optional):

| Param | Meaning |
|---|---|
| `rating` | exact stars 1–5 |
| `maxRating` | that many stars or fewer, 1–5. **Low-rating alerts = `maxRating=3`** |
| `professionalId`, `customerId` | by user id |
| `from`, `to` | inclusive review dates (`yyyy-MM-dd`) read in `zone` (default `UTC`, e.g. `Asia/Kolkata`); give both or neither |
| `search` | comment text, professional or customer name, or booking ref (`GRV-2028`, `grv2028`, `2028`) |
| `sortBy` | `createdAt` (default) or `rating`; `direction` `desc` (default) / `asc` |

Row: `id, rating, comment?, createdAt, bookingId, bookingRef ("GRV-<bookingId>"), professionalId, professionalName, professionalSpecialization?, customerId, customerName`.
Wrapper: `{content, page, size, totalElements, totalPages, last}`. Bad rating / zone / date range → 400.

## `GET /api/admin/reviews/summary?from=&to=&zone=`
`from`/`to` (both or neither; none = all time) apply to `total`, `average`, `distribution`, `lowRatingCount`. The two trend blocks ignore them.

```
{ from?, to?, total, average? (2dp, null if no reviews),
  distribution: [{rating:5,count},…,{rating:1,count}]   // always five entries, 5 → 1
  lowRatingCount,                                       // ≤ 3 stars inside the window
  positive: { days:30, positiveCount, total, percent? },// share of 4–5★ reviews in the last 30 days (1dp)
  monthOverMonth: { thisMonthAverage?, thisMonthCount, previousMonthAverage?, previousMonthCount, change? } }
```
`monthOverMonth` compares the current calendar month (in `zone`) with the previous one; `change` = this − previous, omitted when either month has no reviews (never a fake zero).
