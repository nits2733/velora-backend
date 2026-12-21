# Grihvasu — Real Business Data & Content Requirements

**Scope:** the Grihvasu Customer Website and the Grihvasu Admin Dashboard only.
**Purpose:** to tell the business owner exactly which genuine information, content, photographs and settings must be supplied before these two products can present Grihvasu as a real, trustworthy home-services company.
**Basis:** an inspection of the current website, the current dashboard, and the backend information they use. Nothing was changed. This is a planning document, not sample content. Every example in it is **illustrative only** and must never be published as real information.

Markers used throughout:

- **[BUSINESS INPUT REQUIRED]** — only the business can supply this. It is missing today.
- **[VERIFY WITH BUSINESS OWNER]** — something already exists in the product, but nobody has confirmed that it is true.
- **[SYSTEM GENERATED]** — the software creates this automatically. The business should not type it.
- **[EXTERNAL DEPENDENCY]** — it needs an outside service or approval that does not exist yet.

---

## 1. Executive summary

The good news is that the product is much cleaner than the worry that prompted this review. The customer website contains **no invented phone numbers, addresses, prices, star ratings, testimonials, customer counts, awards or "years of experience" claims.** The developers deliberately left those out. The admin dashboard is a working operations console and holds almost no sample data. The old name "Velora" is not visible anywhere a customer or an administrator would look.

The less comfortable news is that the product is **empty of real business facts** in the places where a customer would look for reassurance, and it makes a handful of promises that the business must be able to keep:

- There is **no way for a customer to contact Grihvasu.** No phone number, no email address, no contact page, no support page. Several screens even tell the customer to "contact Grihvasu".
- The **Privacy Policy and Terms of Service pages are placeholders** that say they are "being finalised". Yet the sign-in and registration screens tell people "By continuing, you agree to Grihvasu's Terms of Service and Privacy Policy".
- There is **no cancellation, refund, warranty or complaint policy** anywhere.
- The website says Grihvasu uses "vetted professionals", that a "dedicated supervisor inspects the finished work", and that quotations are "itemised" and "transparent". The software supports itemised quotations, but **it has no supervisor and no quality-verification step**, and "vetted" is only an administrator's approval tick. These are promises the business must make true in real life, or soften.
- The **service areas, working hours and prices** are not stated anywhere, and there is nowhere in the dashboard to record serviceable cities or PIN codes.
- **All 34 photographs on the website have unknown origin and licence.** Nothing in the project records where they came from.
- Most of the website's wording (headlines, "how it works", FAQ, about text) can only be changed by a developer, not by the admin team.
- Today the database may still contain **sample catalogue data** created during development: sample room categories, 14 sample designs with invented price estimates and stock-photo links, and a demo "professional". Whether the live database still contains these must be checked.

A further, very practical point: **the dashboard has no screen for creating a quotation, and the website has none either.** Quotations are meant to be prepared by the assigned professional. The business must decide how quotations will actually be prepared today (see section 7).

**What to supply first** (details in sections 11 and 13): the legal business identity and contact details; the real list of services and what each covers; the cities and PIN codes actually served; how pricing and quotations work; the privacy, terms and cancellation text; confirmation (or removal) of the quality and vetting claims; and real photographs with the right to use them.

---

## 2. Current implementation audit

### What was inspected

- **Customer Website:** every page, form, wording file and picture. Fifteen working pages were reviewed (seven public pages, three sign-in pages, five signed-in pages), plus the 34 bundled photographs. A development-only style page that is hidden in production was ignored.
- **Admin Dashboard:** all eleven modules (Dashboard, Requests, Professionals, Customers, Quotations, Portfolio, Categories, Reviews, Notifications, Reports, Settings) plus the three sign-in screens.
- **Backend information used by both:** the structure of requests, quotations, categories, designs and offers, and the starting data the database receives when it is first created.
- The live production database was **not** accessed, so the real current content of the catalogue is unknown. This document says what the software contains and what it expects; it cannot say what is currently in the live database.

### Customer Website pages that exist

Public: **Home**, **Services**, **Explore** (design gallery), **Design detail** (inspiration page), **About**, **Privacy Policy** (placeholder), **Terms of Service** (placeholder).
Sign-in: **Login**, **Register**, **Forgot password**.
Signed-in: **Request a service** (four-step form), **My Requests**, **Request detail**, **Profile**, **Notifications**.

### Pages a customer would normally expect that do **not** exist

Contact Us, Help or Support, a stand-alone FAQ page (the FAQ is only a section at the bottom of the Home page), Pricing, Cancellation and Refund policy, Warranty or Guarantee, Service-area (cities) page, separate pages for each service, Testimonials, completed-work gallery, saved addresses. No custom "page not found" wording was found either.

### Admin Dashboard modules and what they manage

| Module | What it is for | Real business information it needs |
|---|---|---|
| Dashboard | Daily operations overview | None typed in; figures are calculated |
| Requests | Review, assign, reassign, record declines, cancel | Reasons typed by staff |
| Professionals | Approve, reject, suspend professionals | Decision reasons |
| Customers | Look-up, private notes, flag, suspend | Notes and reasons |
| Quotations | Monitor quotations, send reminders | Nothing typed (read-only) |
| Portfolio | The design catalogue shown in Explore | Full design content and photos |
| Categories | The list of services and rooms customers see | Full service wording, images, order |
| Reviews | Read customer ratings | None (read-only) |
| Notifications | Operations alerts | None |
| Reports | Business analysis | None (calculated) |
| Settings | Admin's own profile, password, alert toggles | Personal details only |

### Modules the dashboard does **not** have

No place to record **serviceable cities or PIN codes**, no **pricing or rate card**, no **offers or banners** screen (the website can show an offer, but the dashboard has no screen to create one), no **FAQs, testimonials or policy pages**, no **support or complaints** handling, no **payments**, no **supervisor quality verification**, no **work progress** tracking, no **company or business settings** (name, support number, working hours, tax details), and no way for an administrator to **write a quotation** or mark a request as confirmed or completed.

These are listed because the document asks what the business must supply. Where the software has no place to hold it, the information is still needed (for the website text, for staff, for a future version), and the document says so plainly rather than inventing a module.

---

## 3. AI-generated, fabricated, placeholder and demonstration content

This section classifies what is currently present. "Verified" is only claimed where there is evidence.

### A. Genuine existing data

Very little can be confirmed as genuine business fact. What exists and is consistent with the business description you gave:

- The brand name **Grihvasu**.
- The two service types: **Full Home Service** and **Individual Service**.
- The six trade names: **Painting, Plumbing, Electrical, Carpentry, False Ceiling, Modular Kitchen.** They exist in the starting data. **[VERIFY WITH BUSINESS OWNER]** that these are the final official names, because the website's pictures and short descriptions are matched to services by exact name.
- The managed process (customer submits, Grihvasu assigns, customer approves a quotation) is what the software actually does. The supervisor step is **not** something the software does.

### B. AI-generated, fabricated or unverified content

1. **Photographs.** All 34 pictures on the website (home, rooms, Explore, sign-in) have no recorded source or licence. They are generic interior photographs; none shows real Grihvasu work, staff or supervisors. They may be stock, free-licence or AI images; this cannot be determined from the project. **[VERIFY WITH BUSINESS OWNER]**
2. **Starting catalogue.** The database's starting data contains seven room categories (Living Room, Bedroom, Kitchen, Bathroom, Office/Study, Dining Room, Balcony/Outdoor) and fourteen sample designs with titles such as "Serene Minimalist Living Room", with **invented price estimates between ₹35,000 and ₹1,50,000**, and stock-photo links from a free photo site. They were created for development. If they are still live, customers can see them.
3. **A demo professional** called "Velora Studio" (Mumbai, 8 years, described as an "award-winning interior design studio") and a **demo administrator** account. The "award-winning" description is invented. These come from the starting data; whether they still exist in the live database must be checked. **[VERIFY WITH BUSINESS OWNER]**
4. **Explore editorial content** hardcoded into the website: one featured story ("The Sculpted Sanctuary", credited to a "Grihvasu design desk"), seven moodboards, seven "small space makeovers" and two "transformation ideas", plus the word "Trending". The page honestly says these are "inspiration, not completed Grihvasu projects", but a "Grihvasu design desk" byline suggests a team that may not exist, and "Trending" is not backed by any data.
5. **Marketing claims written by developers, not confirmed by the business:** "vetted professionals" (three places), "Supervisor-Verified Execution" (a badge on the home page), "a dedicated Grihvasu supervisor inspects the completed work against clear workmanship standards", "transparent, itemised quotation", "Turnkey home transformations", "bespoke architectural overhauls", "multi-trade sequencing" and "site readiness" coordination, and "consultations" (login page). Each needs a yes/no from the business.
6. **Service descriptions** such as "Gypsum, cove lighting & acoustic panels" for False Ceiling or "Fixtures, piping & leak resolution" for Plumbing were written by a developer as placeholders for when the admin has not entered wording.
7. **Admin login footer** reads "Grihvasu Home Services Pvt. Ltd." **[VERIFY WITH BUSINESS OWNER]** — that is a company name that must match the real registered name, or be removed.

### C. Placeholder or demonstration data

- **Dashboard:** the small "+5%" trend on the *Active Jobs* tile and the count of "1" under *Low-rated reviews* are invented placeholders (they carry a "Mock" label). The professional side-panel figures "Response 98%" and "Acceptance 94%" are also invented placeholders. Four disabled buttons ("Message", "Add Note") are marked "Mock".
- **Dashboard charts:** *Requests by Category* and *Requests by City* use only the latest 50 requests, so they are a sample, not true totals.
- **Website request form:** the budget choices (Under ₹1L, ₹1L–₹3L, ₹3L–₹8L, ₹8L–₹20L, ₹20L+) and the visit times (morning "around 10 AM", afternoon "around 2 PM", evening "around 5 PM") are developer choices, not business decisions. The same budget bands are offered for a small repair and a whole-home project.
- **Admin Dashboard favicon** is a generic green shield, not a Grihvasu logo. The logo on both products is just an icon plus the word "Grihvasu".
- No sample customers, sample bookings, fake transactions or fake reviews exist in either product's own files. The website shows a neutral "temporarily unavailable" message when information cannot be loaded; it does not fill gaps with dummy content.

### D. Missing business information

Everything listed in sections 4 to 9: contact details, legal text, service areas, working hours, pricing rules, inclusions and exclusions, real photographs, FAQ confirmation, and more.

### E. System-generated information

Request numbers (for example "GRV-101"), quotation numbers, customer and portfolio reference codes, all dates and times, request history, notification text and timing, matching scores, all dashboard numbers and reports, customer booking counts and total spend, and professional ratings. The business should **never** type these in.

---

## 4. Customer Website — page-by-page requirements

For each page: what the page does today, what real information it needs from you, and why. Where wording is currently written into the website by developers, "developer change" means the admin team cannot change it themselves.

### 4.1 Home page

The Home page is the shop window. It currently uses developer-written wording and a mixture of live catalogue data and fixed photographs.

**Headline and introduction.** Today: "Thoughtful home services, managed" with a rotating ending ("end to end", "step by step", "with approval", "with care"), and a short description about "dedicated coordination, transparent quotation approval, and supervisor-led verification". Your approved tagline, **HOME SERVICES, MADE SIMPLE**, and the line **One request. Professional assignment. Supervisor-led quality verification.** do **not** appear on the website.
What you need to provide: the final headline, a one- or two-sentence supporting description, and the main button wording (currently "Explore Services" and "Request a Service"). **[BUSINESS INPUT REQUIRED]** Why: this is the first thing every visitor reads and it must say what Grihvasu actually is.

**Hero photograph and "Supervisor-Verified Execution" badge.** The photograph is a generic living room. The badge makes a promise about supervisors. You need to provide an approved hero image (or a real project photo) and confirm whether the badge may stay. **[VERIFY WITH BUSINESS OWNER]**

**Location picker.** The search box lets a visitor pick a city, and the site can detect it automatically by sending the visitor's coordinates to an outside service. You need to decide which cities are offered and whether that outside service is acceptable (it is not mentioned in any privacy text). **[BUSINESS INPUT REQUIRED] [EXTERNAL DEPENDENCY]**

**Offer banner.** Shows one live offer if the admin has created one, otherwise nothing. If you want to promote an offer, you need its wording, price (and "was" price if relevant), what the price is for, small print, and dates. Prices must be genuine. Note that the dashboard currently has no screen to create offers (see section 9). **[BUSINESS INPUT REQUIRED]**

**Two service types ("Dual service pathways").** Wording is fixed: Full Home Services ("multi-service coordination … sequenced on one managed timeline") and Individual Services ("Grihvasu assigns a vetted professional with supervisor oversight"). You need to confirm that Grihvasu really sequences several trades on one timeline for Full Home requests, and that supervisor oversight applies. **[VERIFY WITH BUSINESS OWNER]**

**Essential trades tiles.** Tabs for the six trades, each with a one-line description and a photograph. The photographs and one-liners are matched by service **name**; if a service is renamed in the dashboard, its picture and line silently disappear. You need the final service names, a short customer-facing line for each, and a representative photograph. **[BUSINESS INPUT REQUIRED]**

**Rooms, styles and design teaser.** These are filled from the design catalogue in the dashboard, so they are only as genuine as the catalogue (see 6 and 9). If the catalogue still holds the starting sample designs, they will appear here.

**"Why Grihvasu" (four promises), "How it works" (five steps) and the FAQ (six questions).** All developer-written. The four promises are: managed professional assignment ("vetted, trade-specific professionals"), supervisor-led quality verification, managed coordination, and transparent quotation approval. The five steps are: Submit request, Grihvasu reviews and assigns a professional, Review and approve quotation, Work execution, Supervisor quality verification. You need to confirm each promise is true in real operation, and approve or rewrite each of the six FAQ answers. The weakest answer today is "What if I'm unhappy with the work?", which says "Let Grihvasu know" but gives the customer no phone, email or timeframe. The FAQ also uses the words "Home Project" once, while the rest of the site says "Full Home Service". **[VERIFY WITH BUSINESS OWNER]**

**Closing call to action.** "Ready to transform or maintain your home?" with a short paragraph. Confirm or replace the wording.

**What is missing from the Home page:** real completed-project photographs, customer testimonials (none exist and none should be invented), a contact section, business credentials, any trust numbers. **[BUSINESS INPUT REQUIRED]** — only supply these if they genuinely exist.

### 4.2 Footer (every page)

Today: a one-paragraph description, link columns (Services, Explore, Company, Your Account), links to Privacy Policy and Terms, and "© Grihvasu. All rights reserved." with no year and no company name. There is **no phone, email, address, social link, GST or company registration number.**

You need to provide: official business name and the copyright year, support phone, support email, registered or office address if you wish it shown, social media pages if any, GST number and company registration number if you want them displayed. **[BUSINESS INPUT REQUIRED]** Why: a customer deciding whether to trust a stranger with access to their home looks here first.

### 4.3 Services page

Shows the Full Home Service rooms and the Individual Service trades from the dashboard's Categories, with a four-step process strip and a "Which pathway fits your project?" guide. The page is deliberately "scope only": **no prices, timelines or guarantees**.

For each service the page can show a one-line pitch ("blurb") and a short description, but it **never shows what a service includes or excludes, nor typical jobs, even though the dashboard has fields for them.** The website ignores the "scope" and "typical jobs" the dashboard collects. So even if you fill those in, customers will not yet see them (a developer change would be needed).

What you need to provide for each service: official name, one-line pitch, what is included, what is not included, typical jobs, pricing approach, where it is available. The full template is in section 6 and section 12. **[BUSINESS INPUT REQUIRED]**

Also confirm the two guide lists ("You are renovating or refreshing several rooms", "You already know which trade you need", and so on). **[VERIFY WITH BUSINESS OWNER]**

### 4.4 Individual Service details

There are **no separate pages per service.** Each trade is a tile on the Services page and a tab on the Home page, with no detail beyond one line and a photograph. If you want a customer to understand what "Painting" really covers (wall preparation, putty, primer, paint, brands, how it is measured, what is extra), that detail has to be gathered (section 6) and a page created by a developer. At minimum, supply it so it can be used in the dashboard's Scope field and on a future detail page.

### 4.5 Full Home Service

Today a Full Home Service request asks the customer to pick **a room** ("Which space is the project for?"), not a scope or package, and gives no information about project stages, site inspection or typical timelines. The request wizard describes it as "Design and manage a whole-home project", which sounds designer-led; the business model says Full Home Service is a managed multi-trade requirement.

Information needed **[BUSINESS INPUT REQUIRED]**:

- Which types of project Grihvasu accepts (whole-flat refresh, partial renovation, kitchen makeover, new-home preparation, and so on) and the names for them. Your offerings "Full Home Renovation", "Kitchen Makeover" and "Quick Refresh" are **not present** on the website or in the starting data; only the phrase "Full home renovation" appears as an automatic title on a customer's request card.
- Which trades can be combined in one Full Home request.
- What Grihvasu needs to know about the home (size, number of rooms, condition, whether it is occupied).
- Whether a site visit or inspection always happens before a quotation, and whether it is free or charged.
- The stages a project passes through and what the customer will see at each.
- Which parts are confirmed business capabilities and which are intentions. Be careful: today the software does not schedule or sequence trades. If Grihvasu does this by phone and spreadsheet, say so; do not let the website promise more than is true.

### 4.6 Request submission flow ("Request a service")

A customer must be signed in. The form has four steps. The table of fields below explains each in plain language.

| Field | Mandatory? | What the customer gives | Why Grihvasu needs it | What happens next |
|---|---|---|---|---|
| Service type | Yes | Full Home Service or Individual Service | Decides which services can be chosen | Saved on the request |
| Which service | Yes | A room (Full Home) or a trade (Individual) | Tells operations what kind of professional is needed | Used for matching |
| Describe what you need | No | Free text, up to 4,000 characters | The main description of the work | Read by operations and the assigned professional |
| Budget | No | One of five ranges | Helps prepare a fitting quotation | Used in professional matching |
| Preferred day | Yes | One of the next 7 days (from tomorrow) | A starting point for scheduling | Saved as the requested date |
| Preferred time | Yes | Morning, afternoon or evening | Same | Same |
| City | Yes | Text, 2–80 characters | Where the work is | Used for matching and reports |
| Area or address | No | Text, up to 150 characters | Where the work is, in more detail | Shown to operations and the professional |
| When should work start | No | As soon as possible, within a month, 1–3 months, flexible | Planning | Saved |
| This is urgent | No | A tick box | Flags it for operations | Raises it in the queue; sends an alert if unassigned too long |
| Photos | No | Up to 6 pictures (JPEG, PNG or WebP, 10 MB each) | Helps prepare an accurate quotation | Shown to operations and the professional |

When a customer arrives from a design they liked, the request also records which design they were looking at.

**Missing information that Grihvasu genuinely needs to process a request** (note only; adding fields is a business decision **[BUSINESS INPUT REQUIRED]**):

- **Where exactly:** there is no PIN code and no structured address (house or flat number, locality, landmark). The address is one optional free-text box. Without a PIN code, Grihvasu cannot check whether a customer is in a serviceable area until someone reads the request.
- **Property details:** apartment or villa, size or number of rooms, measurements, whether the property is occupied. For Painting in particular, area is how the price is worked out.
- **A contact number for the visit:** phone is optional at sign-up and absent from the request. Operations and the professional would need it to arrange a visit.
- **Sub-service:** the dashboard supports sub-services under each service, but the form does not let the customer choose one.
- **Agreement:** there is no tick box on the request form acknowledging inspection charges, cancellation terms or privacy.
- **Visit windows:** the morning/afternoon/evening times and the "earliest tomorrow, within 7 days" rule are developer assumptions. Confirm the real rules. **[VERIFY WITH BUSINESS OWNER]**

Confirmation message after submission: "Request submitted. Grihvasu will assign a professional and notify you." A side panel explains three next steps (review and assign; quotation arrives; "No work begins until you approve it").

### 4.7 My Requests and request detail

The customer sees a list of requests with tabs (Active, Past, All) and, on each request, a progress bar (Submitted, Assigned, Confirmed, Completed), the history of events, their own brief, the assigned professional's name and speciality (only after assignment), the quotation, and buttons to cancel, accept or decline a quotation, and rate the work.

**What the customer reads at each stage today:**

- Waiting for a professional: "Finding your professional" — "Grihvasu is matching your request with a suitable professional."
- Professional assigned, no quotation yet: "Professional assigned".
- Quotation sent: "Quotation ready" — "Review it and accept or decline."
- Confirmed with accepted quotation: "Confirmed" — "Your professional will proceed with the work."
- Completed: "This project is complete."
- Cancelled: "This request was cancelled."

These words are clear and customer-friendly, and no technical terms are exposed. Two things to decide **[VERIFY WITH BUSINESS OWNER]**: (1) the customer is told "Quotation accepted. Your professional will proceed with the work", yet the product has no scheduling, no payment step and no supervisor step after that, so the real-world next step has to be communicated by Grihvasu outside the product; (2) there are **no statuses for work in progress, supervisor checking, or verified**, although the home page promises supervisor verification. If supervisor verification is a real promise, the business needs to define what the customer should see.

One screen says: "You declined the quotation. You can cancel or **contact Grihvasu**." There is no way to contact Grihvasu anywhere (see 4.9).

What the request card and detail show that need real business inputs: a "valid until" date on the quotation (the professional or admin must enter a sensible validity period; see section 7), the request number (system generated), and the customer's reasons for cancelling or declining. The reasons offered ("Price is not what I expected", "I need to reschedule", "Timing does not work", "I submitted this twice", "Another reason") are developer choices.

**Payment information:** none exists. No amounts due, no deposit, no invoice, no receipt, no refund. **[EXTERNAL DEPENDENCY]** if payments are wanted later.

### 4.8 Quotation view (customer side)

The customer sees a table of work items (description, quantity with unit, amount), a total in rupees, optional notes, a "valid until" date and Accept / Decline buttons. They do **not** see unit price, tax, deposit, payment terms, quotation number or any terms and conditions, and there is no PDF to download. See section 7.

### 4.9 About Us, Contact Us, Help and Support, FAQ

- **About Us** exists but is entirely developer-written: why Grihvasu exists, two ways to get work done, "four promises", and what the customer can see and do. It deliberately contains **no founders, history, figures, address or team.** Needed: the real company story, who runs it, when and why it started, any real credentials. **[BUSINESS INPUT REQUIRED]** Confirm or rewrite the four promises (never choose a professional; nothing starts before approval; one team coordinates; a supervisor checks the result).
- **Contact Us:** does not exist. **[BUSINESS INPUT REQUIRED]**: support phone, WhatsApp if used, support email, hours, a postal address if wanted, and the promised response time. Decide whether a simple contact page or just contact details in the footer and profile help card is enough for launch.
- **Help and Support:** the profile page has a "Questions about a request?" card that points only to the FAQ, privacy and terms. No contact method.
- **FAQ:** a section of six questions on the Home page only (see 4.1). Needed: real answers about timelines, who to call, payment, warranty, rework and complaints.

### 4.10 Login, registration and profile

**Registration** asks for full name, email, optional phone and a password (8 or more characters with a letter and a digit), then a code sent by email. Customers can only register as customers. **Phone number is optional** — consider whether Grihvasu needs it to arrange site visits. The placeholder "+91 98765 43210" is only an example in the box. **[VERIFY WITH BUSINESS OWNER]**

**Login** uses email and password and then a 6-digit emailed code. One field is labelled "Email or Phone Number" with a hint that a phone number works, but phone sign-in is **not supported** and gives an error. This is a wording problem to be corrected by a developer.

**Profile** shows name, phone, email, a count of active and completed requests, saved designs, and account security. There are **no saved addresses** — the customer types a location afresh on every request.

**Legal consent lines** on login and registration point to Terms and Privacy pages that are not yet written.

### 4.11 Privacy Policy, Terms of Service and other policies

Both pages exist only as placeholders and are hidden from search engines. **[BUSINESS INPUT REQUIRED]** The following are needed, ideally reviewed by a lawyer:

- Privacy Policy (what personal data is collected — name, email, phone, address, photographs of the home, approximate location — how it is used, who sees it, how long it is kept, how to ask for deletion, and the outside services used).
- Terms of Service (what Grihvasu is, how requests, assignment and quotations work, the customer's responsibilities, limits of liability).
- Cancellation and refund policy (when a customer may cancel, any charge, any refund). The product has no payments today, but the customer is told they may cancel at any time before completion without any fee, which the business must confirm.
- Warranty or guarantee statement, if any.
- Quotation terms (validity, what happens if the scope changes on site).
- Complaint and rework process (who to contact, what happens).

### 4.12 Notifications

The wording of in-app and phone notifications comes from the backend, not the website. It was not reviewed in detail. The business should read and approve the notification messages customers receive (request received, professional assigned, quotation ready, and so on). **[VERIFY WITH BUSINESS OWNER]** — the written text is held with the system and changes require a developer.

---

## 5. Business information requirements

### 5.1 Company identity

| Item | Why it is needed | Where it will appear | Status |
|---|---|---|---|
| Official registered business name | Legal clarity; footer; terms; invoices later | Footer, legal pages, admin login screen ("Grihvasu Home Services Pvt. Ltd." appears today and is unverified) | [VERIFY WITH BUSINESS OWNER] |
| Brand name and exact spelling | Consistency | Everywhere | "Grihvasu" is in use — [VERIFY WITH BUSINESS OWNER] |
| Logo (several shapes if possible: full, icon-only, light and dark background) | Brand | Website header, dashboard sidebar, browser tab, sharing previews | [BUSINESS INPUT REQUIRED] — only an icon and the word "Grihvasu" are used today |
| Tagline | Positioning | Home page, page titles, sharing previews | Approved tagline **HOME SERVICES, MADE SIMPLE** is not on the website — [BUSINESS INPUT REQUIRED] to confirm where it should appear |
| Business introduction (2–3 sentences) | Home, About, search listings | Several | [BUSINESS INPUT REQUIRED] |
| About the company and brand story | Trust | About page | [BUSINESS INPUT REQUIRED] |
| Official email | Support, legal | Footer, Contact, policies | [BUSINESS INPUT REQUIRED] |
| Support phone (and WhatsApp if used) | Customers in difficulty | Footer, Contact, request screens | [BUSINESS INPUT REQUIRED] |
| Registered or office address | Legal pages, trust, search listings | Footer, About, policies | [BUSINESS INPUT REQUIRED] — only if you want it public |
| GST number and relevant business registrations | Quotations, invoices, trust | Footer, quotations later | [BUSINESS INPUT REQUIRED] if applicable |
| Website address (domain) | Search listings, sharing, sitemap | System setting | [BUSINESS INPUT REQUIRED] — if not set, the site's technical address defaults to a local development address |
| Copyright year and owner name | Footer | Footer | [BUSINESS INPUT REQUIRED] |

### 5.2 Operational information

| Item | Why | Where it appears | Status |
|---|---|---|---|
| Cities and localities served | Customers need to know before they apply; staff need to reject unserviceable requests | Website (location picker, footer, FAQ), dashboard filters | [BUSINESS INPUT REQUIRED] |
| Serviceable PIN codes | The only precise way to say "yes we come to you" | Request form (not yet captured) | [BUSINESS INPUT REQUIRED] |
| Operating days and hours | Set customer expectations | Contact, FAQ | [BUSINESS INPUT REQUIRED] |
| Customer support hours | Same | Contact | [BUSINESS INPUT REQUIRED] |
| Site inspection availability and charge | Quotations depend on it | FAQ, request form, quotation terms | [BUSINESS INPUT REQUIRED] |
| Appointment rules (notice needed, slots, rescheduling) | The form currently assumes tomorrow-to-7-days and three slots | Request form | [VERIFY WITH BUSINESS OWNER] |
| Emergency service (is it offered, hours, extra charge) | The "urgent" tick box implies some priority | Request form, FAQ | [BUSINESS INPUT REQUIRED]; note: today "urgent" only moves a request up the operations list and triggers an internal alert; it promises no response time |
| Service limitations | Avoid disappointment | Service pages, terms | [BUSINESS INPUT REQUIRED] |
| Communication channels (phone, WhatsApp, email, text) | Customers and staff need to know | Contact, notifications | [BUSINESS INPUT REQUIRED]; only email is sent by the product today **[EXTERNAL DEPENDENCY]** for text messages |

### 5.3 Trust and credibility

Supply only what is real and can be shown.

- **Completed-project photographs** with the customer's written permission where a home or person is identifiable.
- **Customer testimonials and reviews** — real, with permission, with the customer's name or initials as agreed. The product collects star ratings and comments from customers after completion but **shows none publicly**; deciding whether and how to publish them is a business choice. **Never invent testimonials, ratings or review counts.**
- **Licences, certifications, insurance, memberships** held by Grihvasu or its professionals, where applicable.
- **Guarantees or warranties** actually offered (for example, a rework period). The website currently makes none, and none should appear until the business has defined them.
- **The real quality-verification process:** who the supervisors are, what they check, when, and what the customer is told. Today the website describes it; the product does not implement it. **[BUSINESS INPUT REQUIRED]**
- **Business experience or statistics** (years operating, homes completed) only if verifiable. None are shown now, which is correct.

---

## 6. Service catalogue requirements

### How the catalogue works today

The list of services customers see comes from the **Categories** module of the dashboard. There are two groups: **Home Projects** (rooms and whole-home work, used by Full Home Service) and **Individual Services** (the trades). Each category can have sub-categories (one level). The website's pictures and one-line descriptions are matched by exact name.

The starting data contains **seven room categories** and the **six trades**. Your named offerings "Full Home Renovation", "Kitchen Makeover" and "Quick Refresh" are not in the starting data. **[BUSINESS INPUT REQUIRED]**: decide whether they are services in their own right (shown as options), packages, or marketing names.

### Where each piece of information goes

- **Customer-facing today in the website:** name, one-line pitch (blurb), short description, a picture (the website uses its own pictures, not the one uploaded in the dashboard), sub-services listed as "Includes …".
- **Entered in the dashboard but not yet shown to customers:** "scope" (what it covers), "typical jobs", the category image and icon, "browse group" label. They are collected for the future; a developer change is needed before customers see them.
- **Not collected anywhere in the product:** inclusions and exclusions as such, materials and brands, pricing method, starting price, unit, additional charges, estimated duration, inspection requirements, customer preparation, required measurements, availability by location, conditions. These must be recorded by the business (use the template below) so the website can later display them and so staff apply them consistently.

### The reusable service template (explained in plain language)

For every service (and every sub-service that behaves differently), collect the following. A blank version to fill in is in section 12.4.

1. **Official service name.** The exact name customers will see. Keep it identical everywhere because pictures and lines are matched by it. *Customer-facing.*
2. **Service category.** Which group it belongs to: Full Home or Individual, and which trade or room it sits under. *Customer-facing.*
3. **Short description.** One line that says what you get ("Interior and exterior painting with wall preparation"). *Customer-facing.* This is the "blurb".
4. **Detailed description.** A paragraph in plain language. *Customer-facing.*
5. **What is included.** Every task the price normally covers (for example for Painting: surface preparation, putty, primer, two coats). *Customer-facing.* **[BUSINESS INPUT REQUIRED]**
6. **What is not included.** Things customers often assume are covered but are not (for example furniture moving, scaffolding for tall walls, structural repairs). *Customer-facing.*
7. **Sub-services.** The distinct jobs under this service (for example Painting: interior walls, exterior walls, ceilings, wood polish, texture). Only list ones you really offer. *Customer-facing.*
8. **Materials used.** Whether materials come from Grihvasu or the customer, and what is standard. *Customer-facing summary; detailed list internal.*
9. **Brands or quality options.** Only if you genuinely offer a choice (for example "standard / premium"). If you do not, say so. *Customer-facing.*
10. **Pricing method.** How the price is worked out: per square foot, per point, per job, per visit, by inspection, or a mix. The method may differ between services. **[BUSINESS INPUT REQUIRED]** *Customer-facing as a description; the actual rates are internal unless you choose to publish them.*
11. **Starting price.** Optional. Publish only if you are willing to honour it. Currently the website shows **no prices at all** and the FAQ says prices are not listed upfront because every home is different. *Customer-facing if used.*
12. **Unit of measurement.** What the rate applies to (sq. ft., running foot, point, fixture, visit). *Internal and on the quotation.*
13. **Additional charges.** Things that add to the price (extra coats, height, night work, waste removal, minimum visit charge). *Customer-facing summary.*
14. **Estimated duration.** Only if you can stand behind it; give a range, not a promise. *Customer-facing if used.*
15. **Site inspection requirement.** Whether a visit comes before a quotation, whether it is free, and how long it takes. *Customer-facing.*
16. **Customer preparation.** What the customer should do before the visit (clear the room, provide access, electricity and water). *Customer-facing.*
17. **Photographs or measurements the customer should provide.** What helps you quote accurately. *Customer-facing (could be shown on the request form).*
18. **Availability by location.** Which cities or PIN codes this service is available in. *Internal and customer-facing.*
19. **Photographs.** What pictures represent this service (section 8). *Customer-facing.*
20. **Additional conditions.** Anything else (minimum job size, seasonal limits, warranty terms). *Customer-facing.*

Which fields are customer-facing and which are internal is marked above. In general: descriptions, inclusions, exclusions, preparation, inspection details and conditions are public; actual internal rates, margins and supplier details are internal.

### Do not assume every service prices the same way

Painting is naturally measured per square foot. Electrical work is often per point or per job. Plumbing usually depends on the type of job plus parts and labour, and often needs a visit first. False ceiling and modular kitchen are typically measured per area or per running foot, with material grade deciding the price. Carpentry is often per item or per piece of furniture. **[BUSINESS INPUT REQUIRED]** The business must decide each service's method; the software allows a quantity, unit, rate and amount on every line, or a single lump-sum line, so it can hold any of these.

---

## 7. Pricing and quotation information

### What the software supports today

A quotation is a list of lines. Each line has a **description**, and optionally a **quantity, unit, rate (unit price) and amount**. If quantity and rate are both given, the amount must equal quantity multiplied by rate. A line with only an amount is a lump sum. The total is added up automatically. A quotation can carry **notes** and a **"valid until" date**. Customers can **accept or decline** it; a decline may include a reason. Staff can see all quotations and can send the customer a reminder. A quotation belongs to one request, and a request has at most one quotation. Once sent, it cannot be changed or replaced.

### What the software does **not** support today

A quotation number (the system produces a reference such as "QT-12" for admin display only), separate labour, material, additional-work, visit-charge or tax lines or totals, GST, discounts, deposit or payment terms, quotation terms and conditions, material specifications, a downloadable or printable PDF for the customer, revisions, multiple quotations, and automatic expiry. If any of these are needed, they must be written as ordinary lines or in the notes for now, or built later.

### Who prepares quotations — an open question

The product says the **assigned professional** prepares the quotation. Yet **neither the website nor the Admin Dashboard has a screen where a quotation can be created or sent**; the dashboard shows quotations read-only and can only send reminders. The business must decide how quotations will be produced in practice at launch (for example by the operations team, with a screen added later). **[BUSINESS INPUT REQUIRED]** This is one of the most important operational decisions in this document.

### Pricing types the business must choose between

- **Fixed price:** one known price for a defined job (for example "supply and fit a ceiling fan").
- **Starting price:** "from ₹X", with the final price set after inspection.
- **Per square foot, per running foot, per point, per fixture:** price is rate times measured quantity.
- **Inspection-based quotation:** price only after a site visit. This is what the website's FAQ implies today.
- **Material-dependent price:** varies with brand or grade chosen.
- **Labour charges and material costs:** whether shown separately or together.
- **Additional work:** extra work found on site; how it is priced and approved.
- **Visit or transport charge:** whether any, and whether waived if the customer accepts.
- **Taxes:** whether prices are inclusive or exclusive of GST, and at what rate.
- **Discounts:** only genuine ones. The website can show an offer with an original and a discounted price, but only if the admin enters them.

### How a price should be shown to a customer

Decide, per service, whether the website shows: nothing (today), "Price after inspection", "Starting from ₹X per unit", or a full rate card. Whatever is shown must match what quotations actually say. **Published prices and starting prices are business-provided; calculated or typed-in quotation figures come later from the person preparing the quotation.** Do not publish any price you have not confirmed.

### What the person preparing a quotation needs to enter (illustrative layout)

For a quotation on a request, they need to provide: the work lines (description, quantity, unit, rate, amount), any notes about materials and exclusions, and a validity date. They should have in front of them: the request details and photographs, the property measurements from the visit, the service's rate rules, and the approved materials and brands. The quotation number, request reference, customer details, and the total are **[SYSTEM GENERATED]**.

Illustration only: Painting, 1,200 sq. ft. × ₹20 = ₹24,000; Electrical, 5 points × ₹500 = ₹2,500; Plumbing, 2 jobs × ₹1,500 = ₹3,000; total ₹29,500. These numbers are an example of the layout and are not Grihvasu's prices.

### Quotation information list

| Information | Needed from | Status |
|---|---|---|
| Quotation number | System | [SYSTEM GENERATED] (admin sees "QT-n"; customer does not see a number) |
| Request reference | System | [SYSTEM GENERATED] ("GRV-n") |
| Service details and work description | Person preparing | Supported (line descriptions) |
| Material specifications | Person preparing | Only as free text in lines or notes |
| Quantities and measurements | Person preparing | Supported |
| Labour and material costs | Business rule | Not separated; as lines |
| Additional costs | Business rule | As lines |
| Taxes | Business rule | [BUSINESS INPUT REQUIRED]; not supported as a separate item |
| Total | System | [SYSTEM GENERATED] |
| Validity period | Business rule | Supported (a date); no automatic expiry |
| Terms and conditions | Business | [BUSINESS INPUT REQUIRED]; not displayed |
| Acceptance or rejection | Customer | Supported |

---

## 8. Photographs and visual assets

### What exists now

Thirty-four photographs ship with the website: six home-page pictures (hero, full home, individual, band, FAQ, why-Grihvasu), six trade tiles (painting, plumbing, electrical, carpentry, false ceiling, modular kitchen), seven room pictures (living, bedroom, kitchen, bathroom, dining, office, balcony), eleven Explore pictures (one story, one moodboard, seven makeovers, two transformations), and one sign-in picture. They are generic home-interior photographs. They show no people, workers, supervisors or uniforms. The project holds **no record of their source or licence**, so they cannot be assumed to be owned, licensed for commercial use, or genuine Grihvasu work. **[VERIFY WITH BUSINESS OWNER]** Anything uploaded through the dashboard (category images, designs, avatars) is stored with an outside photo service; items not stored there are flagged "External image" in the dashboard.

Several pictures are used for the wrong job if kept: a generic bathroom photo stands in for "Plumbing", a generic kitchen for "Modular Kitchen". Replace them with real work where you have it.

### What to provide (keep it small)

You do not need a photograph per sub-service. One good photograph can represent a service. A sensible launch set:

| Where it appears | What to provide | Shape | Size | Notes |
|---|---|---|---|---|
| Home page hero | One strong, real photograph of a finished home or work in progress | Landscape (about 3:2 or wider) | at least 1920 × 1280 | Must be a real Grihvasu project or an approved licensed image; avoid text in the picture |
| Full Home Service panel and About | One whole-home or multi-room project | Landscape | at least 1600 × 1100 | Real finished project preferred |
| Individual Service panel | One representative single-trade job | Landscape | at least 1600 × 1100 | |
| Each of six trades (tile) | One real photograph per trade: Painting (a finished painted room or wall preparation), Plumbing (bathroom or kitchen fixtures installed), Electrical (switchboard or lighting installation), Carpentry (door, cabinet or furniture), False Ceiling (a finished ceiling with lighting), Modular Kitchen (an installed kitchen) | Landscape, about 3:2 | at least 1400 × 900 | One per trade is enough |
| Before-and-after pairs | Two matching photographs of the same space, same angle, before and after | Same shape for both | same | Needed only for Painting, Modular Kitchen, and perhaps False Ceiling; they are the most persuasive proof |
| Room tiles (seven rooms) | Replace only the rooms you actually take on | Landscape | at least 1600 × 1100 | Optional for launch; keep the current ones only if their rights are confirmed |
| Explore editorial (story, moodboards, makeovers, transformations) | Decide first whether to keep this content. If kept, supply photographs of real work or clearly label as inspiration | Mixed | at least 1600 × 1000 | The 11 pictures are the heaviest to replace; consider removing the editorial at launch and relying on the design catalogue |
| Design catalogue (dashboard Portfolio) | For each design: a gallery of up to 10 pictures; the first is the cover | Landscape or portrait | at least 1600 px on the long side, up to 10 MB each | Must be real Grihvasu projects, or licensed pictures clearly labelled as inspiration |
| Service category images (dashboard Categories) | One picture per category | Landscape | at least 1200 × 800 | The website currently uses its own pictures, not these |
| Sign-in side picture | One brand photograph | Portrait about 4:5 | at least 1400 × 1750 | |
| Team and field photographs | Supervisors and crews at work in branded attire, if you want them shown | Landscape or square | at least 1200 px | Only with written permission from each person |
| Logo and favicon | Logo in several versions; a simple square icon | Square / wide | vector or at least 512 px | |
| Sharing image | One image for link previews on messaging apps | 1200 × 630 | | None exists today |

### What makes a picture suitable

Real work, well lit, level and sharp, shot in daylight, free of clutter and personal items, without visible house numbers, family photographs or faces. No watermarks. No text embedded. Same-angle for before-and-after pairs.

### Customer permission

Needed whenever a customer's home, belongings, or any person is recognisable, and always for testimonials. Keep a record of the permission. Photographs taken by Grihvasu's own staff are Grihvasu's to use only if their agreement says so.

---

## 9. Admin Dashboard — data requirements by module

The dashboard is an operations console. Most of its screens work on information created by customers and by the system. What the admin team **must enter or maintain by hand** is limited to the following.

### 9.1 Dashboard (overview)

**Displayed:** the number of requests awaiting assignment, urgent requests, how long the oldest has waited, new requests (today and this week), active jobs, jobs completed this month, cancellation rate, average time to assign, average rating, a seven-day trend, requests by status, a list of "needs attention" items, and a recent-activity feed. **[SYSTEM GENERATED]** — all of them, and the owner should not type any.

**Invented placeholders to ignore or remove:** the "+5%" on *Active Jobs* and the "1" under *Low-rated reviews*. The *Requests by Category* and *Requests by City* charts use only the latest 50 requests, so they are indicative only. The "Full audit log" link on this page leads to the wrong place.

**Needs business configuration:** the colour bands for "how long a request has waited" (green under 6 hours, amber 6–24 hours, red over 24 hours) are fixed by the developer; and what counts as "urgent" waiting too long is set in the system. Confirm that these match your real service targets. **[VERIFY WITH BUSINESS OWNER]**

### 9.2 Service management and category management (the "Categories" module)

This is where the services customers see are created. For each category or sub-category the admin enters: name, an admin-only description, group (Home Projects or Individual Services), parent (for sub-services), whether it is visible to customers, picture, icon, display order, one-line pitch, scope, browse group (a filter label) and typical jobs.

Why it matters: customers see exactly this list when they choose what to request. A hidden category disappears from customer view and cannot be requested. Customers cannot request anything that is not created here.

Already exists: the starting data created the six trades and seven room categories; none of the presentation fields are filled by default, and the dashboard flags categories as "incomplete" if image, icon, pitch or order is missing. Some earlier setup scripts copied sample presentation from the old customer app. **[VERIFY WITH BUSINESS OWNER]** whether the live list and wording are genuine.

What the dashboard does **not** let you record: inclusions, exclusions, price, pricing method, unit, duration or location. Record these in the service template (section 12.4) until a place is built.

### 9.3 Design catalogue (the "Portfolio" module)

This holds the designs shown in Explore. Each design takes: title, description, category, optional owner (admin records only; customers never see it), a gallery of up to 10 photographs, price estimate, area, project duration, room size, budget range, materials, style tags (up to 10), a badge label, display order, cover shape, and draft or published status.

It is described as "Curate interior design showcases … and baseline cost estimates for client consultations", and it asks for a **price estimate** before a design can be published. This wording and field are design-agency flavoured. The managed home-services business is not a design agency, so decide: do you want a catalogue of designs at all, and if so, should it carry price figures? **[BUSINESS INPUT REQUIRED]** If you keep it, every published design must be a real project or be clearly presented as inspiration, and any price estimate must be genuine. Note that the website currently **does not display** price, area, duration or budget fields from a design; it shows only title, description, pictures, style and materials.

### 9.4 Offers

The website can show one promotional offer. The backend supports offers and the website reads them, but the **dashboard has no Offers screen**. An offer needs: a small heading, a title, a subtitle, a picture, button wording and where it leads, a price and a "was" price, what the price is for, small print, and start and end dates. **[BUSINESS INPUT REQUIRED]** — only if the business actually runs promotions. If no offer is live, nothing appears, which is acceptable for launch.

### 9.5 Location and serviceability

**Not implemented.** City is free text on requests, customers and professionals, and there is no list of serviceable cities, localities or PIN codes, no unsupported-area handling and no location-specific charges. **[BUSINESS INPUT REQUIRED]** Supply the list of served cities and PIN codes anyway (section 12.3): it is needed for the website's wording, the location picker, the FAQ, staff decisions, and for any future area check. Do not assume that any city appearing in reports is actually serviceable.

### 9.6 Customer management

The admin does not enter customer details. Customers supply their name, email, phone and addresses themselves, and the system supplies sign-up date, request count, total value, cancellations and review count (**[SYSTEM GENERATED]**). Staff may add an **internal note** (up to 2,000 characters), **flag** a customer (with an optional reason) and **suspend** a customer (reason required). The note and flag are never shown to the customer. The business should define when a flag or suspension is appropriate so staff apply it consistently. **[BUSINESS INPUT REQUIRED]**

### 9.7 Request management

For each request staff see the customer's details, the brief, photographs, budget, preferred timing and history, plus a ranked list of suggested professionals. Staff **enter**: the choice of professional; a reason when reassigning (optional) or recording that a professional declined (required); and a reason when cancelling on a customer's behalf (optional, and **shown to the customer**). Request number, dates and history are **[SYSTEM GENERATED]**.

Gaps: there is no structured cancellation reason picker for staff, no button for staff to mark a request confirmed or completed, no internal request notes (a "Add Note" button is a disabled placeholder), no in-product messaging, and no way for staff to create a request for a customer who phones in. Decide how phone-in requests will be handled. **[BUSINESS INPUT REQUIRED]**

### 9.8 Professional assignment

To assign sensibly, the admin team relies on the professional's information: speciality, city, years of experience, availability, rating, past work, and a score the system calculates. This information comes from the professional's own profile and approval; **the admin cannot edit a professional's profile or create a professional.** Staff approve, reject, suspend or reinstate, with a written reason that the professional sees. The business must decide **what proof it requires before approving** a professional (identity, trade experience, references, certificates, police check) and where those records are kept, because the product records only the decision. **[BUSINESS INPUT REQUIRED]** The label "Verified" in the dashboard means "approved by an admin", not quality-checked.

One word to fix: a button reads "Assign **Technician**" while everywhere else says "Professional".

### 9.9 Quotation management

Read-only: staff can see all quotations (including drafts), their status, line items, validity, whether the customer opened it, and send a reminder (at most once a day). Staff **cannot** create, edit, send, withdraw or replace a quotation. See section 7 for the open question.

### 9.10 Work execution and quality verification

Nothing exists. There is no work schedule, no progress record, no completion checklist, no supervisor, no sign-off. To support the supervisor-led quality promise, the business first needs to define, on paper: who the supervisors are, what they check for each service, how a job is passed or sent back, what evidence (photographs, checklist) is kept, and what the customer is told. **[BUSINESS INPUT REQUIRED]** The dashboard's login screen mentions "finance coordinators", but no finance screens exist.

### 9.11 Payments and transactions

Nothing exists: no payments, deposits, invoices, refunds or payouts. The only money in the product is quotation totals, customer budget ranges and the customer's "total spend" (a total of quotation values). Do not enter or invent any payment history. If you intend to collect money through the product, a payment provider is needed **[EXTERNAL DEPENDENCY]**; otherwise state clearly how customers will pay and record it elsewhere.

### 9.12 Customer support and feedback

No tickets or complaints exist. The Reviews screen is read-only: ratings, comments, a rating distribution, and alerts for low ratings (3 stars or below). Define a complaints process: where customers report problems, who answers, within what time, and how a complaint is recorded. **[BUSINESS INPUT REQUIRED]** Decide also whether verified customer reviews may be published (a customer's rating and comment currently go only to Grihvasu).

### 9.13 CMS and website settings

There is **no content management for the website.** The only website content an admin can change from the dashboard is the services list, the design catalogue and (through the system, not the dashboard) offers. Homepage wording, FAQs, About text, policies, banners, contact details and locations all require a developer. Consider whether the admin team should be able to maintain FAQs, policies and contact details themselves; if so, that is a future requirement, not something to assume exists.

### 9.14 Business settings

The Settings screen holds only the administrator's own name, title (display only), phone, location, photo, password and two alert switches (critical urgent-request alerts; new-professional sign-up alerts), plus theme, a read-only system status and the audit log. **No company name, support contact, working hours, tax, currency or service-level settings exist.** Currency (Indian rupees) and time zone (India Standard Time) are fixed. The password rule is fixed at 8–100 characters with a letter and a digit; the admin screen also shows a fixed "Email code on every login" badge.

### 9.15 Reports

All **[SYSTEM GENERATED]**: repeat customers, quotation acceptance rate, average quotation value, time to assign, conversion funnel (submitted, assigned, confirmed, completed), requests by category, city and type, cancellation reasons, a professional leaderboard and optional trend charts. Report quality depends on good data entry: an accurate city on requests, and a reason on cancellations (older cancellations show "Not recorded"). Reports **cannot** be trusted for city breakdown until customers enter cities consistently. No numbers need to be typed.

---

## 10. Business-provided versus system-generated information

**Business-provided data** (only the owner can confirm):
company name, logo, tagline, introduction, About story, contact details, support hours, addresses, tax and registration numbers, the list of services and their wording, what each includes and excludes, pricing method and any published prices, served cities and PIN codes, appointment and urgency rules, policies and legal text, FAQ answers, the quality-verification process, guarantees, photographs, testimonials (with permission), offer details, rules for approving professionals, rules for flagging and suspending customers.

**Customer-provided data:**
name, email, phone, password, request description, address and city, preferred day and time, budget range, urgency, photographs, whether the request follows a design, cancellation and decline reasons, review rating and comment, profile photo, saved designs.

**Admin-entered operational data:**
which professional is assigned or reassigned, reasons for decline or cancellation, approval decisions with reasons, customer notes, flags and suspensions, category and design content, reminders sent, the administrator's own profile.

**System-generated data** **[SYSTEM GENERATED]**:
request numbers, quotation and customer and design reference codes, every date and time, the request history, status changes, notifications, professional match scores and ranking, quotation totals, customer booking counts and spend, professional ratings and counts, every dashboard figure and report, the audit log, system status.

**Externally sourced data** **[EXTERNAL DEPENDENCY]**:
payments and refunds (no provider exists), text-message sending (none exists), automatic city detection (uses an outside service not yet covered by any privacy text), photograph storage (an outside photo service is used), email sending (an outside email provider is used; **verify the sending address and sender name are the business's real ones**), verified identity or background checks for professionals (nothing exists), and any review platform if reviews are to be published.

---

## 11. Priorities

### Priority 1 — Required before real customers use it

| Item | Why it cannot wait |
|---|---|
| Official business name, support phone, support email, hours | A customer must be able to reach you; several screens tell them to |
| Privacy Policy and Terms of Service (final text) | The sign-in screens already say customers agree to them; the pages are placeholders |
| Cancellation and refund statement | The product tells customers they can cancel freely; the business must confirm what is true |
| Final list of services with names, one-line pitches and what is included and not included | This is what customers choose from; the live list may still contain sample entries |
| Cities and PIN codes actually served | Prevents requests Grihvasu cannot fulfil |
| How pricing and quotations work (method per service, inspection, who prepares the quotation, validity, tax) | A customer's whole decision turns on the quotation, and no one can currently create one in the product |
| Decision on each marketing claim (vetted, supervisor-verified, itemised, turnkey, bespoke) | Public statements that are not true create legal and trust risk |
| Real or confirmed-licensed photographs for home, six trades and categories; removal of anything unlicensed | Unlicensed images are a legal risk; generic images undermine trust |
| Confirmation of what is in the live database (sample categories, sample designs, demo professional and admin accounts) | Sample content must not reach customers |
| Definition of how supervisors verify work, even if done manually | It is the headline promise |
| Support and complaints route (who, how, how fast) | Customers with a problem need somewhere to go |

### Priority 2 — Needed for smooth operation shortly after launch

Budget ranges per service type (the current five are generic); appointment rules and slots; property details to capture on the request (PIN code, property type, size); a decision on collecting a phone number; the rules for approving professionals and where proof is kept; rules for flagging and suspending customers; the FAQ in full; the real About story; completed-project photographs with before-and-after pairs; a real logo, favicon and sharing image; guarantee or warranty wording; real testimonials if available; notification wording approved by the business; how payments are collected and recorded.

### Priority 3 — Future enhancements

A published reviews section; per-service detail pages that show inclusions, exclusions and typical jobs; a content screen so the admin team can edit FAQs, policies and contact details without a developer; quotation numbers, tax lines and printable quotations; structured saved addresses; a serviceable-area check at request time; work-progress tracking and a supervisor sign-off step; payments; text-message notifications; team and credentials pages.

Why this order: Priority 1 covers anything that makes the business unreachable, legally exposed, or dishonest. Priority 2 smooths daily operations. Priority 3 would be nice but customers can be served safely without it.

---

## 12. Fill-in templates

Fill these in plain words. Leave a field blank if it truly does not apply, and write "Not offered". Do not guess; mark uncertain answers "to confirm".

### 12.1 Company information

- **Official registered business name:**
- **Brand name as it should appear (and spelling):**
- **Tagline:** (currently approved: HOME SERVICES, MADE SIMPLE)
- **Secondary line:** (currently: One request. Professional assignment. Supervisor-led quality verification.)
- **Short business introduction (2–3 sentences):** What Grihvasu is and who it is for.
- **Registered address (if it can be shown publicly):**
- **GST number (if applicable):**
- **Company registration number (if applicable):**
- **Website address:**
- **Year to show in the copyright line:**
- **Logo files supplied:** (full logo / icon only / light and dark versions)

### 12.2 Contact and support information

- **Support phone number:**
- **WhatsApp number (if used) and what it is used for:**
- **Official email address:**
- **Support hours (days and times):**
- **How quickly you promise to reply:**
- **Where customers should report a problem with completed work:**
- **Social media pages (if any):**
- **Escalation contact for serious complaints (role, not necessarily name):**

### 12.3 Service locations

For each city:
- **City name:**
- **Localities or areas served:**
- **PIN codes served (list):**
- **Services available here (all, or list):**
- **Services not available here:**
- **Any extra charge for this location:**
- **Areas you cannot serve and what a customer there should be told:**

### 12.4 Service catalogue (one copy per service)

- **Official service name:**
- **Group:** Full Home Service / Individual Service
- **Category (trade or room):**
- **Short customer-facing description (one line):**
- **Detailed description (a short paragraph):**
- **What is included (list every task):**
- **What is not included (list):**
- **Sub-services offered (list only what you really offer):**
- **Materials used (supplied by whom, what standard):**
- **Brands or quality options (or "none offered"):**
- **How customers should provide measurements or photographs:**
- **What the customer must do before the visit:**
- **Is a site visit needed before a quotation? Free or charged? How long?:**
- **Typical jobs (short list customers recognise):**
- **Estimated completion time (a range, only if you can honour it):**
- **Available locations:**
- **Photographs to provide:**
- **Additional conditions (minimum job size, seasons, warranty):**
- **Internal notes (not shown to customers):**

### 12.5 Service pricing (one copy per service; internal unless you choose to publish)

- **Service:**
- **Pricing method:** fixed / starting price / per sq. ft. / per running foot / per point / per fixture / per visit / quotation after inspection / mixed
- **Unit of measurement:**
- **Rate or starting price (if published):**
- **Is the rate internal only, or published on the website?:**
- **Labour and materials shown together or separately?:**
- **Additional charges and when they apply:**
- **Visit or inspection charge, and whether waived on acceptance:**
- **Minimum charge:**
- **Tax treatment (price includes GST or GST added):**
- **Discounts, if any (genuine, with conditions and dates):**
- **Who approves a price different from the rate card:**

### 12.6 Service inclusions and exclusions

A short list per service. It can be merged into 12.4 if you prefer; it is separated here because customers most often argue about exactly this.
- **Service:**
- **Always included:**
- **Included only when stated in the quotation:**
- **Never included:**
- **Common extra charges:**

### 12.7 Homepage content

- **Main headline:**
- **Supporting description (1–2 sentences):**
- **Main button wording and second button wording:**
- **Hero photograph (file):**
- **Full Home Service blurb:**
- **Individual Service blurb:**
- **Four or five reasons to choose Grihvasu (each: title and one sentence — only things that are true today):**
- **How it works (steps and a one-line explanation of each):**
- **Closing call to action:**
- **Which claims you confirm are true today:** vetted professionals / supervisor-led verification / itemised quotation / one coordinated team / other:
- **Which claims to remove or soften:**

### 12.8 About Us content

- **Why Grihvasu was started (a paragraph):**
- **What makes the model different (managed, not a marketplace):**
- **Who runs it (names and roles, only those happy to be shown):**
- **When it started and where:**
- **Credentials or memberships (genuine only):**
- **Our promises to customers (confirm each is operationally true):**

### 12.9 FAQs (one block per question)

- **Question:**
- **Answer:**
- **Is it true today? (yes / no / to confirm):**

Questions every customer will ask and that need real answers: How much will it cost? Is there an inspection fee? How soon can you come? Which areas do you serve? How do I pay? Can I cancel and is there a charge? What if I am unhappy with the work? Is the work guaranteed? Who will come to my home? How do I contact you?

### 12.10 Policies and legal content

- **Privacy Policy:** (attach the final text)
- **Terms of Service:** (attach)
- **Cancellation and refund policy:** (attach or state)
- **Warranty or guarantee (if any):** (attach)
- **Quotation terms and conditions:** (attach)
- **Complaint and rework process:** (describe)
- **Reviewed and approved by (name, date):**

### 12.11 Photographs and visual assets

For each photograph:
- **File name:**
- **What it shows:**
- **Service it represents:**
- **Where it should appear:**
- **Taken by / source:**
- **Licence or ownership proof:**
- **Customer permission obtained? (yes / no / not needed):**
- **Before-and-after pair? (yes / no):**
- **Landscape or portrait:**
- **Original size in pixels:**

### 12.12 Testimonials and customer reviews

- **Customer name (or initials) as they agreed to be shown:**
- **City or area:**
- **Service they used:**
- **Their words (exact):**
- **Rating they gave (if shown):**
- **Written permission obtained? (yes / no):**
- **Date permission given:**
- **Source (message, form, email):**

### 12.13 Quotation rules

- **Who prepares quotations at launch:**
- **Who approves them before they go to the customer:**
- **Site visit required first? (by service):**
- **Standard validity period (days):**
- **How tax is shown:**
- **Required terms and conditions text on every quotation:**
- **What happens if the scope changes on site:**
- **Can a customer ask for a change, and who handles it:**
- **If a quotation is declined, what do we do next:**
- **Deposits or advance payments (if any):**

### 12.14 Operating hours and service rules

- **Operating days and hours:**
- **Support hours:**
- **Earliest and latest booking notice (for example, from tomorrow, up to 7 days ahead):**
- **Visit time windows offered:**
- **How an "urgent" request is handled and promised response time:**
- **Emergency service offered? Hours and extra charge:**
- **Rescheduling and cancellation rules:**
- **Service limitations:**

### 12.15 Additional information found during the audit

- **Budget ranges to offer on the request form (by service type):**
- **Information to capture on the request (PIN code, property type, size or area, contact phone, sub-service):**
- **Wording for customers who sign up but cannot be served in their area:**
- **Decision on the Explore design catalogue: keep, shrink or remove; who writes and approves editorial content:**
- **Decision on the Explore editorial text and "Grihvasu design desk" byline:**
- **Whether to publish customer reviews, and in what form:**
- **Names of offerings: Full Home Renovation, Kitchen Makeover, Quick Refresh — are they services, packages or marketing names:**
- **Terminology: one name to use everywhere for the Full Home offering:**
- **Sender name and address for emails customers receive:**
- **Approval of the wording of notifications customers receive:**
- **Professional approval requirements (documents and checks) and where proof is kept:**
- **Process for supervisors (who, what they check, how a job is passed or sent back):**
- **Rules for flagging and suspending a customer:**
- **How phone-in or walk-in requests are recorded:**
- **How payments will be collected and recorded (outside the product for now):**
- **Confirmation of whether the live database still contains sample categories, sample designs, and demo professional and admin accounts:**

---

## 13. Consolidated outstanding information checklist

Status key: **AV** = Available and verified · **AU** = Available but needs verification · **MB** = Missing — business input required · **NA** = Not applicable · **SG** = System-generated · **ED** = External dependency. No item is marked AV because nothing found in the product has been confirmed by the business.

"Provider": O = business owner, OPS = operations team, L = legal adviser, M = marketing, S = supervisor lead.

| # | Information required | Where used | Why needed | Provider | Priority | Status | Exists today? / needs verification |
|---|---|---|---|---|---|---|---|
| 1 | Official business name | Footer, legal pages, admin login | Legal clarity | O | 1 | AU | A company name appears on the admin login screen; unverified |
| 2 | Support phone | Footer, Contact, request screens | Customers must reach you | O | 1 | MB | No |
| 3 | Support email | Same | Same | O | 1 | MB | No |
| 4 | Support hours and reply time | Contact, FAQ | Expectations | OPS | 1 | MB | No |
| 5 | Privacy Policy | /privacy; sign-in screens | Legal consent | L | 1 | MB | Placeholder only |
| 6 | Terms of Service | /terms; sign-in screens | Legal consent | L | 1 | MB | Placeholder only |
| 7 | Cancellation and refund policy | Request pages, terms | Customers told cancellation is free | O + L | 1 | MB | No (a "no fee" implication exists) |
| 8 | Final service list (names, group, parent, visibility) | Dashboard Categories; Home; Services; request form | What customers can request | O | 1 | AU | Six trades and seven rooms from starting data; may include samples |
| 9 | One-line pitch for each service | Categories; Home; Services | Customer understanding | M + O | 1 | MB | Developer placeholders only |
| 10 | Inclusions and exclusions for each service | Service pages (future), staff guidance | Avoid disputes | O + OPS | 1 | MB | No |
| 11 | Served cities and PIN codes | Location picker, FAQ, staff | Fulfilment | O | 1 | MB | No |
| 12 | Pricing method per service | FAQ, quotation rules, staff | Consistency | O | 1 | MB | No |
| 13 | Who prepares quotations at launch | Operations | No screen exists to create one | O | 1 | MB | No |
| 14 | Quotation validity, tax and terms | Quotations | Customer clarity | O + L | 1 | MB | Validity date supported; tax and terms not |
| 15 | Confirmation of each marketing claim | Home, About, Services, sign-in | Honesty | O | 1 | AU | Present in copy; unconfirmed |
| 16 | Supervisor quality process and customer-visible wording | Home, About, request screens | Core promise | S + O | 1 | MB | Not implemented; copy exists |
| 17 | Photographs (hero, full home, individual, six trades) with proven rights | Home, Services, About | Trust, legality | M | 1 | AU | 34 pictures; origin unknown |
| 18 | Check of live database for sample/demo content (categories, designs, demo accounts) | Customer site and dashboard | Sample content must not reach customers | O + OPS | 1 | AU | Starting data contains samples; live state unknown |
| 19 | Complaint and support route | Profile, FAQ | Customers with problems | OPS | 1 | MB | No |
| 20 | Logo, favicon, sharing image | Both products | Brand | M | 2 | MB | Icon-only placeholders |
| 21 | Approved tagline placement | Home, titles | Positioning | M + O | 2 | MB | Tagline not on the website |
| 22 | About Us story and credentials | About | Trust | O | 2 | MB | Generic copy only |
| 23 | FAQ answers (6 plus new) | Home | Customer questions | OPS | 2 | AU | Six developer-written answers |
| 24 | Budget ranges by service type | Request form | Useful quotations | OPS | 2 | AU | Five generic ranges |
| 25 | Request form details (PIN code, property type, size, phone, sub-service) | Request form | Process requests properly | OPS | 2 | MB | Not collected |
| 26 | Appointment rules and visit windows | Request form | Scheduling | OPS | 2 | AU | Developer assumptions |
| 27 | Emergency/urgent handling | Request form | Expectations | OPS | 2 | MB | Urgent flag only |
| 28 | Rules to approve professionals and proof storage | Dashboard Professionals | Quality | O + OPS | 2 | MB | Decision only recorded |
| 29 | Rules for flagging and suspending customers | Dashboard Customers | Consistency | OPS | 2 | MB | No |
| 30 | Notification wording | Customer and admin notifications | Customer experience | OPS | 2 | AU | Written by developers |
| 31 | Email sender name and address | Emails | Trust, deliverability | O | 2 | AU | Verify with provider |
| 32 | Payment collection method | Operations | Cash flow | O | 2 | ED | No payment function |
| 33 | Completed-project and before/after photographs | Home, Services, catalogue | Proof | M | 2 | MB | None |
| 34 | Testimonials with permission | Home | Trust | M | 2 | MB | None (correctly none) |
| 35 | Warranty or guarantee wording | Services, terms | Trust | O + L | 2 | MB | None |
| 36 | Decision on Explore design catalogue and editorial | Explore, dashboard Portfolio | Keep or remove sample content | O + M | 2 | AU | Editorial hardcoded; catalogue may hold samples |
| 37 | Names and definitions: Full Home Renovation, Kitchen Makeover, Quick Refresh | Services, request form | Match business offerings | O | 2 | MB | Not present as options |
| 38 | Single terminology for the Full Home offering | Whole site | Consistency | O | 2 | AU | Mixed wording |
| 39 | Offer details (if running promotions) | Home banner | Promotions | M | 3 | NA until used | No Offers screen in dashboard |
| 40 | Team and field-staff photographs | About | Trust | M | 3 | NA | None |
| 41 | Published reviews policy | Home | Social proof | O | 3 | NA | Ratings collected, not shown |
| 42 | GST and registration numbers on quotations | Quotations | Compliance | O | 2 | MB | Not supported |
| 43 | Request numbers, quotation totals, dates, history, reports, matching scores | Everywhere | — | — | — | SG | Generated by the system |
| 44 | Text-message channel | Notifications | Reach customers | O | 3 | ED | Not available |
| 45 | Customer location auto-detect approval | Home | Privacy and accuracy | O | 2 | ED | Uses an outside service; no privacy text |
| 46 | Website address (domain) | Search listings, sitemap | Correct public links | O | 1 | MB | Defaults to a local address if not set |

---

## 14. Final recommendations for completing the real-data migration

1. **Start with a one-page "truth sheet."** Before touching any screen, write down the real answers to: who you are legally, how customers reach you, where you work, what you do and do not do, how you price, and what your quality check really is. Everything else follows from it.
2. **Check what is live first.** Have the technical team (not the content team) look at what the live database currently shows to customers — sample rooms, sample designs, demo professional and admin accounts — and decide what to remove. Do not publish new content on top of unknown old content. This document could not look at the live data.
3. **Make the claims match reality, not the other way round.** If supervisors do not yet inspect every job, change the wording ("a supervisor reviews completed work" only when it is true) or start the process before launch. If professionals are not formally vetted, do not say "vetted".
4. **Fix the contact and legal gaps before any marketing.** A customer cannot be asked to agree to documents that do not exist, and cannot be told to "contact Grihvasu" without a way to do it.
5. **Decide who writes quotations.** This is the single most important operational gap: no screen in either product creates one. Choose a launch method, then decide what to build next.
6. **Decide the extent of the design catalogue.** The dashboard's Portfolio module, its price-estimate field and the Explore editorial lean towards an interior-design agency, which is not the business you described. Either shrink them to genuine, clearly labelled examples, or hold them back until you have real completed projects.
7. **Collect photographs in one batch** using the list in section 8, with a spreadsheet recording source and permission for each. Replace the generic set gradually; do not let an unlicensed picture stay live.
8. **Use the templates in section 12** in the order of the Priority 1 table. Give each template to the person who actually knows the answer (owner, operations, supervisor lead, adviser), not to one person for all of them.
9. **Separate "wording a developer must change" from "content the admin team can change".** Today the service names, one-line pitches, images, designs and offers can be changed from the dashboard; headlines, FAQ, About, policies, contact details and the "How it works" text cannot. Send the approved text to the developers in one batch so it is changed once.
10. **Keep service names exactly consistent.** The website matches pictures and lines to services by exact name; a spelling change in the dashboard makes them vanish.
11. **After entering data, review both products as a customer and as an administrator,** end to end, once, looking for any sample name, placeholder, English that sounds like marketing from another company, or claim you cannot prove.
12. **Re-check this document after launch preparation,** and move anything still marked MB or AU into a dated list with an owner.

*End of document. This file lists requirements only; it does not contain real Grihvasu business data and no figure in it should be published.*
