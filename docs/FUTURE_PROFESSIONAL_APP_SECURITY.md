# Future professional app - security requirements

Status: **Future Scope - Not Yet Developed.** This is not a gap in the current system. Grihvasu uses managed assignment: customers submit requests, Grihvasu assigns a professional, supervisors verify quality. Nothing here adds product functionality; it lists what the backend and the future app must satisfy when the app is built.

## Backend (already present or to confirm before launch)
- Approval: only `APPROVED` professionals may be assigned (done) and may write portfolio items (done; items start DRAFT, admin publishes). Decide whether SUSPENDED professionals keep access to already-assigned bookings; if not, reject them in `JwtAuthFilter` or the services.
- Ownership: every booking, quotation and portfolio route must stay keyed on the principal id (non-owner -> 404).
- No professional browsing/marketplace: customers never list or choose professionals; Explore and booking DTOs must keep omitting professional contact data.
- Uploads: reuse `/api/media/upload` (validator, 20/h limiter, EXIF stripping); stored URLs pass `ImageUrlPolicy`.
- Quotes: amounts server-validated (`@Digits`, quantity x unit price reconciliation, <=50 lines); re-audit if payments are added.
- Account: professional sign-up stays PENDING until admin approval; OTP/login limits apply unchanged.

## App
- Store access/refresh tokens in the platform secure store (Keychain/Keystore), never plain storage or logs.
- Push tokens: register per authenticated user, remove on logout/suspension.
- Do not render customer-supplied URLs as links unless `https`; treat customer notes/photos as untrusted, show no raw EXIF data.
- Customer address/phone visible only for the assigned, active booking.
- Certificate-validated TLS only; no secrets in the bundle; deep links must not bypass auth.
- Re-run this audit (30 categories) on the app and its new endpoints before release.
