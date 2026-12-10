# Offers API (home offer banner)

An admin publishes an offer; the customer app shows the first live one on Home in place of its static "Get started" card.
Nothing is seeded: an empty list means the app keeps its card.

## Public (no auth)

`GET /api/offers/active` — live offers, `sortOrder` then `id` ascending. `[]` when none, never 404.
`Cache-Control: public, max-age=60`.

```json
[{ "id": 1, "eyebrow": "LIMITED OFFER", "title": "…", "subtitle": null, "imageUrl": "https://res.cloudinary.com/…",
   "ctaLabel": "Claim offer", "targetType": "SERVICE", "targetValue": "5", "endsAt": "2026-12-31T18:29:59Z",
   "originalPrice": 1499.00, "price": 499.00, "priceLabel": "Inspection fee",
   "footnote": "100% waived once you approve the quote" }]
```

Null fields are sent as `null` (not omitted). **Live** = `active` and (`startsAt` is null or `<= now`) and (`endsAt` is null or `> now`).

**Price block** (all four optional, `null` when unset): `originalPrice` and `price` are rupee amounts as JSON numbers
(the app adds the ₹); show `originalPrice` struck through next to `price`. `priceLabel` is what the price is for,
`footnote` the small print under it. They are plain data: nothing in the backend charges or discounts anything.

`targetType`: `SERVICES` (Services tab), `SERVICE`, `CATEGORY`, `EXPLORE` (Explore tab), `NONE` (not tappable).
`targetValue` is a **category id as a string** (`"5"`) for `SERVICE` and `CATEGORY`, and `null` for the other types.
There is no slug column on categories, so ids are used. `SERVICE` and `CATEGORY` both accept any active category.

## Admin (ADMIN role)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/offers` | every offer in display order, each with computed `status` |
| POST | `/api/admin/offers` | create, 201 |
| PUT | `/api/admin/offers/{id}` | a field **omitted** keeps its value; an explicit `null` clears a nullable one |
| PATCH | `/api/admin/offers/{id}/active` | `{ "active": true\|false }` |
| DELETE | `/api/admin/offers/{id}` | 204; the uploaded image is queued for cleanup |

Admin item: `id, eyebrow, title, subtitle, imageUrl, imagePublicId, ctaLabel, targetType, targetValue, originalPrice, price,
priceLabel, footnote, startsAt, endsAt, active, sortOrder, status, createdAt, updatedAt` (nulls sent as null).
`status`: `OFF` (switched off, wins over everything) → `EXPIRED` (`endsAt <= now`) → `SCHEDULED` (`startsAt > now`) → `LIVE`.

Body fields (all optional in the JSON, rules below): `eyebrow` (≤40), `title` (**required**, ≤120), `subtitle` (≤200),
`imageUrl` (≤1000, stored exactly as sent), `imagePublicId` (optional), `ctaLabel` (≤40), `targetType` (**required**),
`targetValue`, `originalPrice`, `price` (0 to 99,999,999.99, at most 2 decimals), `priceLabel` (≤40), `footnote` (≤100),
`startsAt`, `endsAt` (ISO instants), `active` (default true), `sortOrder` (default 0, lower first).
Blank strings are stored as null. `title` and `targetType` cannot be cleared.

400 when: title missing/blank, a length is exceeded, `endsAt` is not after `startsAt`, `targetType` missing or unknown,
a `SERVICE`/`CATEGORY` target has no value, a non-numeric value, a category that does not exist or is inactive, or a
value is given for `SERVICES`/`EXPLORE`/`NONE`, a price is out of range, `originalPrice` is set without `price`, or `price`
is not lower than `originalPrice` (checked against the merged result on PUT). Nothing is saved on a 400.


## Image upload

Upload through the existing `POST /api/media/upload` route with `folder=offers` (admin-only, like `categories`), then send
the returned `url` (and optionally `publicId`) as `imageUrl`. Saving attaches the upload; replacing or clearing the image,
or deleting the offer, queues the old asset for cleanup. An upload never attached to an offer is expired by the cleanup job.

Admin actions are recorded in the audit log (`OFFER_SAVED`, `OFFER_VISIBILITY`, `OFFER_DELETED`).
