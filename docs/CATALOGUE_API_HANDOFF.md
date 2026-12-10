# Catalogue API handoff (categories, portfolio / designs, uploads)

For the admin dashboard and customer app sessions. Base path `/api`. Errors everywhere use one shape:
`{"timestamp","status","error","message","path"[, "fieldErrors"]}` — 400 validation / bad request, 401 no or bad token,
403 wrong role, 404 not found, 409 state conflict, 429 upload rate limit.

## Auth summary

| Endpoint | Who |
|---|---|
| `GET /categories`, `GET /explore/**` | public (no token) |
| `GET /categories?includeInactive=true` | public, but only an ADMIN token gets hidden ones |
| `POST/PUT/PATCH/DELETE /categories/**` | ADMIN |
| `GET /portfolio/**` | ADMIN |
| `POST/PUT/DELETE /portfolio` | PROFESSIONAL (own items) or ADMIN |
| `PATCH /portfolio/{id}/status` | ADMIN |
| `POST /media/upload` | any signed-in user; folders `portfolio`, `portfolio-covers`, `portfolio-gallery`, `categories`, `category` (and their sub-folders) ADMIN only; `pro-portfolio` PROFESSIONAL or ADMIN; anything else (e.g. `avatars`, `inspiration`) any signed-in user |
| `GET /media/cleanup/status` | ADMIN |
| `POST /uploads` (**deprecated**) | any signed-in user; `PORTFOLIO_*` purposes: ADMIN (stored in `portfolio-covers` / `portfolio-gallery`) or PROFESSIONAL (stored in `pro-portfolio/covers` / `pro-portfolio/gallery`); CUSTOMER 403; refused (400) if cloud storage is not configured |

## Uploads

`POST /api/media/upload` — `multipart/form-data`: `file` (JPEG/PNG/WebP, ≤ 10 MB, real bytes checked, not just the
declared type), `folder` (optional, lower-case `a-z0-9_-`, up to 4 `/` parts; default `uploads`). Use `portfolio` for
design images and `categories` for category images (admin token). Rate limited (default 20/hour/user).

```json
201 {
  "secureUrl": "https://res.cloudinary.com/<cloud>/image/upload/v17/velora/portfolio/ab12.jpg",
  "publicId": "velora/portfolio/ab12",
  "secure_url": "<same as secureUrl>", "public_id": "<same as publicId>",
  "format": "jpg", "bytes": 183422, "width": 1600, "height": 1067
}
```
Failures: 400 invalid type / empty / too large / bad folder, 403 folder not allowed for the role, 429 rate limit.
Professionals submitting their own portfolio work upload to `folder=pro-portfolio` (or through the legacy endpoint, which
routes them there): a namespace separate from the admin catalogue. They cannot write into the admin folders by either endpoint.
`POST /api/uploads` keeps working (response `{url}` + `Deprecation: true` header); portfolio purposes there refuse the
local-disk fallback. Migrate to `/media/upload`; no removal date is set.

## Categories

`GET /categories` → list in display order, each top-level with `subcategories`:
```json
{ "id": 1, "name": "Kitchen", "description": "...", "serviceGroup": "HOME_PROJECT",
  "imageUrl": "https://res.cloudinary.com/...", "imagePublicId": "velora/categories/k1",
  "parentId": null, "active": true, "displayOrder": 1, "icon": "home", "blurb": "...", "scope": "...",
  "browseGroup": "...", "typicalJobs": ["..."], "subcategories": [ { "...": "same shape" } ] }
```
Customers only get active categories (a hidden parent hides its subtree). `imagePublicId` is absent for legacy images.

* `POST /categories` (create) and `PUT /categories/{id}` (**full replacement**: presentation fields are cleared when omitted).
* **`PATCH /categories/{id}`** — partial; omitted/null = unchanged, `""` clears an optional text field, `typicalJobs: []` clears
  the list. Fields: `name, description, serviceGroup (top-level only), imageUrl, imagePublicId, active, displayOrder, icon,
  blurb, scope, browseGroup, typicalJobs`. `displayOrder` can be changed but not cleared (use PUT). No re-parenting.
* `PATCH /categories/{id}/image` `{ "imageUrl": "<secureUrl>", "publicId": "<optional>" }` — attaches an uploaded image; the
  previous Cloudinary asset is queued for destruction.
* `DELETE /categories/{id}` → 204; 409 when it has subcategories, bookings or portfolio items.
* **`POST /categories/{id}/reassign`** `{ "targetCategoryId": 2, "deleteSource": true }` →
  `{ "sourceCategoryId": 1, "targetCategoryId": 2, "movedPortfolioItems": 4, "sourceDeleted": true }`.
  Atomic. 400 same category or different `serviceGroup`; 404 either missing; 409 target hidden, or (with `deleteSource`) source
  has subcategories / bookings — nothing is moved then. Without `deleteSource` bookings do not block the move.
  Typical dashboard flow for "delete a category that still has designs": reassign with `deleteSource: true`.

## Portfolio / designs

Admin detail/create/update response (`GET /portfolio/{id}`, `POST`, `PUT`, `PATCH .../status`):
```json
{ "id": 7, "title": "...", "description": "...", "category": { "id": 1, "name": "Kitchen", "...": "..." },
  "professionalId": null, "coverImageUrl": "<images[0]>", "coverImagePublicId": "velora/portfolio/a",
  "images": ["<url0>", "<url1>"],
  "imageAssets": [ { "url": "<url0>", "publicId": "velora/portfolio/a", "sortOrder": 0 },
                   { "url": "<url1>", "publicId": null, "sortOrder": 1 } ],
  "status": "ACTIVE", "styleTags": ["Japandi"], "priceEstimate": 640000, "displayOrder": 3, "badge": "...",
  "coverAspectRatio": 1.5, "bookingRefCount": 0, "activeBookingRefCount": 0, "createdAt": "...", "updatedAt": "..." }
```
`images` is the gallery in display order; the first is the cover. `publicId` is null for legacy/external images (never destroyed).

Create / replace body (`POST /portfolio`, `PUT /portfolio/{id}` — PUT is a **full replacement**; resend everything):
`title`, `categoryId` (required) + optional `description, status (ACTIVE default|DRAFT), images[] (≤10, ordered),
imagePublicIds[] (optional, same length as images, null for none), styleTags[], priceEstimate, areaSqft, projectDuration,
roomSize, budgetMin, budgetMax, materials, displayOrder, badge, coverAspectRatio`. `imagePublicIds` is optional: when omitted
the id is derived from the URL if it is this app's own Cloudinary delivery URL. A supplied id that does not match its URL → 400.
Images dropped by an update, and all images of a deleted item, are queued for Cloudinary destruction.

**Design detail extras (optional, both create and replace):**
```json
"hotspots": [ { "x": 0.62, "y": 0.31, "title": "Wall-Mounted Planter Grid", "body": "optional, <= 240 chars" } ],
"materialDetails": [ { "name": "Wall-Mounted Planters", "finish": "Powder-Coated", "description": "...", "suitability": "...", "alternative": "..." } ]
```
* `hotspots` (max 8): pins on the cover photo (`images[0]`). `x`/`y` are fractions 0..1 from the left/top (required); `title`
  required ≤ 60; `body` ≤ 240. List order = pin number. Sending pins without any image → 400.
* `materialDetails` (max 12): `name` required ≤ 100; `finish` ≤ 60, `description` ≤ 300, `suitability` ≤ 150, `alternative` ≤ 150.
* **Omitted = kept, `[]` = cleared** (unlike the rest of the PUT body, which is a full replacement). Exception: if the cover
  image changes and `hotspots` is not sent, the pins are **dropped** so they never sit on a different photo. Resend pins to keep
  them on the new cover. Materials are never dropped by a cover change.
* Returned (omitted when empty) by `GET /portfolio/{id}`, create/replace responses and `GET /explore/designs/{id}`; the explore
  list is unchanged. Same visibility, caching and cleanup rules as the rest of the design.

**Publish / unpublish:** `PATCH /portfolio/{id}/status` `{ "status": "DRAFT" }` (or `ACTIVE`). A DRAFT disappears from
`/explore/**` and from professional matching immediately (server caches are cleared).

Admin list `GET /portfolio?category=&search=&style=&professionalId=&status=&page=&size=&sortBy=&direction=` → page object
`{content[], page, size, totalElements, totalPages, last}`; `size` max 50.

### Customer app (public)

* `GET /explore/designs?category=&style=&search=&sortBy=curated|newest&page=&size=` → page of
  `{id,title,summary,categoryId,categoryName,coverImageUrl,coverAspectRatio,badge,styleTags[],imageCount,priceEstimate,createdAt}`.
  Only ACTIVE designs in visible categories (category and its parent active). `category` includes subcategories.
* `GET /explore/designs/{id}` → `{id,title,description,categoryId,categoryName,coverImageUrl,coverAspectRatio,badge,styleTags[],`
  **`images[]`** (complete gallery of URLs, ordered, cover first)`,priceEstimate,areaSqft,projectDuration,roomSize,budgetMin,budgetMax,materials,createdAt}`
  `hotspots[]` and `materialDetails[]` (see above; each omitted when empty)
  (no `summary` / `imageCount`; empty fields omitted). 404 for drafts / hidden categories.


* `GET /explore/styles` → `[{name,count}]`, most used first. Same visibility rules, computed with one `GROUP BY` query.
* All URLs are the exact Cloudinary `secure_url`s the dashboard saved.

## Caching (customer refresh strategy)

* Server: Caffeine, in memory, per instance. `categories` 1 h, `exploreDesigns` / `exploreStyles` 10 min — only a safety net:
  **every admin write (category create/update/patch/image/delete/reassign, portfolio create/update/status/delete) clears the
  caches after the transaction commits**, so the server is fresh immediately. (A multi-instance deployment would need a shared
  cache; today there is one instance.)
* HTTP: `/explore/**` responses carry `Cache-Control: public, max-age=120`. `/categories` has no cache header.
  So the customer app can be up to ~2 minutes behind an admin change on explore pages; refetch on app foreground / pull to
  refresh and treat anything older than 2 minutes as stale. Admin endpoints are never cached by the server for admins.

## Cloudinary asset lifecycle

* Public ids are stored in `categories.image_public_id`, `portfolio_items.cover_image_public_id`, `portfolio_item_images.image_public_id`.
* **Managed namespaces** (the only ones whose assets are ever derived from a URL or destroyed): `velora/portfolio/`,
  `velora/categories/`, `velora/category/`, `velora/portfolio-covers/`, `velora/portfolio-gallery/`, `velora/pro-portfolio/`.
  Avatars, booking inspiration, vision images and everything else are never touched, even if their URL is pasted into a record.
* When an update replaces/removes an image, or a category/portfolio item is deleted, the freed public ids are written to the
  `cloudinary_cleanup_tasks` table **in the same DB transaction** (so a rollback queues nothing). A scheduler (every minute) then
  destroys them on Cloudinary after commit: it re-checks that no category/cover/gallery row still references the id (shared
  assets are kept), treats "not found" as done, and on failure retries with exponential backoff (1 min, doubling, cap 6 h) until
  8 attempts, then parks the task as `FAILED` for inspection. `public_id` is unique in the queue, so no duplicate jobs.
* Only ids under managed namespaces are ever destroyed; legacy / external / `/files/` images have no public id and are skipped.
  Tuning: `app.media-cleanup.{enabled,max-attempts,batch-size,initial-backoff,max-backoff,sweep-interval}`.
* **Abandoned uploads.** Every admin upload into `portfolio*` / `categories` / `category` folders (both endpoints) is recorded in
  `cloudinary_uploads`. Saving the asset on a category, cover or gallery removes the record. A record still present after
  `app.media-cleanup.unattached-ttl` (default 24 h) is checked once more for references; if unreferenced it is queued in the
  same cleanup queue (retries/backoff above), otherwise just forgotten. Professional (`pro-portfolio`), avatar, inspiration and
  vision uploads are **not** tracked and never expire automatically.
* `GET /api/media/cleanup/status` (ADMIN) → `{"unattachedUploads": n, "pendingCleanupTasks": n, "failedCleanupTasks": n}`.
  `failedCleanupTasks` > 0 means Cloudinary kept refusing; inspect `cloudinary_cleanup_tasks.last_error`.

