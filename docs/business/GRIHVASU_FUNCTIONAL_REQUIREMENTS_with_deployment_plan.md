# Grihvasu — Functional Requirements Document (Stage 3)

**Status:** Stage 3 of 6 (Requirement Finalisation) — **Ready for business approval, with explicitly documented pending items** (Section 12). Not every individual requirement or technical choice in this document is approved: items marked [ASSUMPTION], [PENDING], [EXISTING BEHAVIOUR — CONFIRM] or [PLANNING BASELINE] still need a decision. No design, architecture or implementation is included or implied.
**Canonical document:** this file is the canonical requirements document. The older standalone `GRIHVASU_FUNCTIONAL_REQUIREMENTS.md` is a superseded duplicate (kept only until the business owner permits its removal).
**Primary source:** `Work Distribution..docx` (referred to as **WD** with its section numbers).
**Decision source:** discovery decision log (referred to as **D#**; see Section 13).
**Additional planning source:** `GRIHVASU Production Deployment Plan`, Version 2, dated 15 December 2026 (referred to as **PDP**). Its provider, region, pricing and rollout details are reproduced as planning references, not as final architecture approval or provider commitments.
**Rule of this document:** every requirement is marked **[CONFIRMED]** (stated in WD and/or confirmed by the business owner), **[EXISTING BEHAVIOUR — CONFIRM]** (the software does this today; not yet confirmed for the new operating model), **[ASSUMPTION]** (reasonable reading, not yet confirmed) or **[PENDING]** (needs a business decision or a value). Deployment details taken from PDP are additionally labelled **[PLANNING BASELINE — validate at Stage 4]**. Nothing marked [ASSUMPTION], [PENDING] or [PLANNING BASELINE] is an approved implementation decision.

---

## 1. Purpose, scope and sources

### 1.1 Purpose
Define, in business terms, what the Grihvasu software must do so that Grihvasu can operate as a project-management-driven interior company in which the Director does not personally manage every project (WD §Final Advice; target 50–100 simultaneous projects).

### 1.2 In scope
Customer enquiry to project closure for interior and home-service work: customers, site visits, quotations, projects, workforce allocation, materials, daily reporting, payments, quality inspection, complaints, change orders, closure, customer communication, dashboards and the permissions that govern them.

### 1.3 Out of scope (this document)
- Target architecture, data model, APIs, screens, migrations, implementation plan (Stages 4–6). Section 10 includes the previously discussed deployment plan only as a planning reference and environment constraint; final architecture and provider choices remain for Stage 4.
- Payment gateway (D5); WhatsApp and SMS for customer notifications (D19). SMS for login OTP is a separate pending decision (FR-COM-07).
- Stock / inventory management (D8).
- Professional (worker) logins (D20d-1).
- The written SOP documents proposed at the end of WD.

### 1.4 Terminology (kept as in WD)
| Term | Meaning |
|---|---|
| Director | Overall business control, strategic decisions, exceptional approvals. |
| Admin / Admin & Project Coordinator | Central controlling function: customers, quotations, payments, project monitoring. |
| Project Supervisor | Controls the site; level 1 of the execution department. |
| Professionals / Skilled Workforce | People who perform the work (carpenter, electrician, plumber, painter, POP technician, aluminium technician, glass technician, tile technician, modular-kitchen technician); level 2. |
| Design & Technical | Provides measurements, drawings, technical specifications and technical inputs. |
| Department / function / designation | A department is a group (WD §1). A function is a responsibility (e.g. "Quotation and pricing"). A designation is a job title shown to people. None of these is automatically a system account type (see Section 3). |

---

## 2. Confirmed business decisions register

All entries are confirmed by the business owner unless marked otherwise. Detail is in the sections referenced.

| # | Decision | Section |
|---|---|---|
| D1 | One kind of **staff account** whose abilities come from **configurable permissions**. One person may hold several responsibilities. Customers remain a separate kind of user. | 3 |
| D2 | **Admin owns** the final commercial quotation (pricing, margins, customer communication, project finances). Professionals, supervisors and the technical team give **estimate / technical inputs only** and never author or send a quotation. | 5.3 |
| D3 / D3a | **Director approval is required for exceptions:** discount above a limit, margin below a limit, special terms or credit. Whether a very high quotation total alone should also require approval was offered as an option and **not selected**; it has **not been explicitly decided** (see 12.2). **Limit values are pending.** | 5.3, 7, 12 |
| D5 / D5a / D5b | Payments are **recorded and verified with proof**; no payment gateway; customer pays outside the software; customer **sees payment requests and receipts**. **Admin records, Director verifies** (four-eyes). Director verifies only payments **above a configurable threshold**. Admin cannot change payment terms or give credit. | 5.8 |
| D6 | Daily report is **internal**. Admin curates a short **customer update** with photos. | 5.7 |
| D7 | Site visits are scheduled **internally by Admin**. Customer sees date, time, visitor and status only. Measurements, photos, report stay internal. Customer cannot reschedule. | 5.2 |
| D8 | Materials: per-project requirement, supplier, quoted/paid amount, delivery status. **No stock/inventory. No consumption/wastage in first scope.** | 5.6 |
| D9 | Closure: Supervisor files inspection → Admin verifies inspection and pending work → customer confirms (or Admin records it) → final payment → closure. **No per-project Director sign-off.** | 5.11 |
| D10 | Change order: Admin creates it with cost; customer approves in web/app **or** Admin records approval with note/proof; work blocked until approved; Supervisor only reports the need. | 5.10 |
| D11 | **One dashboard** for Director and Admin; views and actions depend on permissions. | 5.13, 3 |
| D12 | Supervisors use a **mobile-friendly web page** (phone browser), not an app-store app. | 5.12 |
| D13 / D13a | A supervisor can handle **many projects**. Each project has **one primary supervisor**; Admin may **add more**. Additional supervisors have the **same powers**; the **primary is accountable** in metrics. | 5.5 |
| D14 | **Delayed project** = today is after the planned end date **or** any task is past its deadline and not done. A missed daily report is not a delay trigger. | 5.13 |
| D15 | **Supervisor Performance** = on-time task % and daily-report-filed %. Quality/rework deferred. | 5.13 |
| D16 | All **20 stages** are the internal reference. Only a defined subset is customer-visible. Tracks are separate (enquiry, quotation, payment, project). | 4 |
| D17 | **Complaints:** customer submits (text + photos) in web/app against a project; Admin assigns, records resolution, can escalate to Director; customer sees status. | 5.9 |
| D18 | Customer messages show a **functional team label**; the **actual staff sender is recorded internally**. | 5.14 |
| D19 | Customer channels: **in-app, push and email** for key items. **No WhatsApp or SMS.** | 5.14 |
| D20a | Existing bookings/quotations are **mock/test data**; clean transition, no dual workflow, no migration of mock records as genuine business records. | 9 |
| D20b | **Separate staging and production databases** (planned, not yet provisioned). | 10 |
| D20d-1 | **Professionals have no login at launch.** Supervisor records their activity, attendance and shortages. | 3, 5.5 |
| D20d-2 | **Admin manages the design showcase.** | 5.15 |
| D20d-3 | Workforce = **employees and contractors**, each a record with a type, no login. | 3, 5.5 |
| D20d-4 | Customer sees **assigned supervisor and assigned trades**, not individual worker names. | 6 |

---

## 3. Organisation and access model

### 3.1 Departments, functions, designations, people, accounts, permissions
Confirmed (WD §1, §11; D1): these six things are different and must not be merged.

| Concept | Meaning | Example |
|---|---|---|
| Department | Functional group of the company | Administration |
| Functional responsibility | A duty someone performs | Quotation preparation |
| Designation | Job title | Admin & Project Coordinator |
| Employee / worker identity | A real person | — |
| Account | A login | Staff account |
| Permission | An allowed action | "Record payment" |

### 3.2 People types
| Type | Has login at launch? | Notes |
|---|---|---|
| Customer | Yes (separate from staff) | Own data only. |
| Staff (Director, Admin, Supervisor, Technical, Accounts-type duties, Customer-support-type duties) | Yes, one account type | Abilities come only from permissions granted. One person may hold several duties [CONFIRMED, WD §1 "Important", D1]. |
| Professional / skilled worker (employee **or** contractor) | **No** | Stored as a record with trade and type. Activity recorded by a Supervisor [CONFIRMED, D20d-1, D20d-3]. |

Employees (staff) are not the same as workers. A Supervisor is a staff member with login. A carpenter is a worker record, whether employee or contractor. The software must never assume that "employee" means "has an account", or that "contractor" means "supervisor" [CONFIRMED].

### 3.3 Functional teams are labels, not roles
The customer-communication teams in WD §5 (Customer Relationship/Admin, Estimation & Commercial, Project Coordination, Technical, Assigned Supervisor, Accounts & Billing, Customer Support) are **functional labels**, not separate account types. No fictitious employees or departments are to be created [CONFIRMED, WD §5].

### 3.4 Responsibility allocation (from WD §4, preserved)
| Activity | Admin | Supervisor | Professionals |
|---|---|---|---|
| Customer enquiry | Responsible | — | — |
| Customer registration | Responsible | — | — |
| Site visit scheduling | Responsible | Executes visit | Assists |
| Site measurements | Records and coordinates | Responsible | Assists |
| Quotation preparation | Responsible | Provides technical inputs | — |
| Quotation approval | Coordinates | — | — |
| Project creation | Responsible | — | — |
| Supervisor assignment | Responsible | — | — |
| Work allocation | Monitors | Responsible | Executes |
| Material requirements | Coordinates | Identifies requirements | Reports shortages |
| Material procurement | Responsible | Verifies requirements | — |
| Daily progress | Monitors | Reports | Updates supervisor |
| Quality inspection | Monitors reports | Responsible | Maintains quality |
| Customer payment | Responsible | Reports milestones | — |
| Additional work | Processes approval | Identifies and reports | Executes after approval |
| Project completion | Coordinates closure | Certifies completion | Completes work |

Because professionals have no login (D20d-1), "Professionals" entries are performed through the Supervisor's record [CONFIRMED]. Reporting line: Professionals → Supervisor → Admin → Director [WD §8].

### 3.5 Permission requirements
- **FR-ACC-01** Staff access shall be governed by permissions granted per staff member, not by a fixed job title. [CONFIRMED, D1]
- **FR-ACC-02** A staff member may hold any combination of duties (e.g. Admin + Estimation). [CONFIRMED, WD §1]
- **FR-ACC-03** Supervisors shall see and act only on projects they are assigned to (primary or additional). [ASSUMPTION — consistent with WD "Supervisor controls the site"; confirm]
- **FR-ACC-04** Director and Admin share one dashboard; what each sees and can do depends on permissions. [CONFIRMED, D11]
- **FR-ACC-05** Customers shall see only their own data. [CONFIRMED in principle; standard]
- **FR-ACC-06** The following actions shall require a specific permission that is **not** given to Admin by default: verify a payment above threshold; approve a commercial exception; change payment terms or grant credit; approve an authorised exception to the "no work without approved quotation" rule. [CONFIRMED for first three — WD §2F, §10, D3/D5a; fourth is [PENDING], see 12.2]
- **FR-ACC-07** Supervisors cannot approve additional charges, change approved designs, or promise a different completion date to the customer. [CONFIRMED, WD §3]
- **FR-ACC-08** The exact list and naming of permissions is not defined here. [PENDING — Stage 4]

**Acceptance criteria**
- AC-ACC-1: A staff member given only "Supervisor" duties cannot open a project they are not assigned to.
- AC-ACC-2: A staff member with both Admin and Supervisor duties can perform actions of both.
- AC-ACC-3: A person with Admin duties but without the "verify payment" permission cannot verify a payment.
- AC-ACC-4: The system does not allow a professional/worker record to sign in.
- AC-ACC-5: A Supervisor cannot approve a change order or alter a quotation.

---

## 4. The 20-stage operating workflow

### 4.1 Principles
- **FR-WF-01** The 20 stages below are the **internal reference** visible to staff with permission. [CONFIRMED, D16]
- **FR-WF-02** Enquiry, quotation, payment and project are **separate tracks** with their own states. The 20-stage view is **derived from** them. [CONFIRMED direction, D16] Whether stage is derived automatically or set manually is **[PENDING — confirm at Stage 4]**; the business owner asked to re-confirm this at design time.
- **FR-WF-03** Stages must not be merged into one for convenience. [CONFIRMED]
- **FR-WF-04** Stage terminology must remain as in WD. [CONFIRMED]

### 4.2 Stages
| # | Stage (WD wording) | Responsible (WD §6) | Customer-visible? | Customer-visible label group (D16) |
|---|---|---|---|---|
| 1 | New Enquiry | Admin | **Yes** | Enquiry received |
| 2 | Customer Requirements Collected | Admin | No | — |
| 3 | Site Visit Scheduled | Admin | **Yes** | Site visit scheduled |
| 4 | Site Inspection Completed | Supervisor | **Yes** | Site visit completed |
| 5 | Design & Estimation | Technical / Admin | No | — |
| 6 | Quotation Prepared | Admin | No | — |
| 7 | Quotation Sent | Admin | **Yes** | Quotation sent |
| 8 | Awaiting Customer Approval | Admin | **Yes** | Awaiting your approval |
| 9 | Advance Payment Pending | Admin | **Yes** | Advance payment |
| 10 | Project Confirmed | Admin | **Yes** | Confirmed |
| 11 | Supervisor Assigned | Admin | **Yes** | Supervisor assigned |
| 12 | Material Procurement | Admin | No | — |
| 13 | Project Execution Started | Supervisor | **Yes** | Execution started |
| 14 | Work in Progress | Supervisor | **Yes** | In progress |
| 15 | Quality Inspection | Supervisor | No | — |
| 16 | Final Inspection | Supervisor / Admin | **Yes** | Final inspection |
| 17 | Final Payment Pending | Admin | **Yes** | Final payment |
| 18 | Project Completed | Admin | **Yes** | Completed |
| 19 | Customer Feedback | Admin | **Yes** | Feedback |
| 20 | Project Closed | Admin | **Yes** | Closed |

Internal-only stages: **2, 5, 6, 12, 15** [CONFIRMED, D16]. The exact customer-facing wording above is a working label **[ASSUMPTION]**; business to confirm wording.

### 4.3 Stage requirements
- **FR-WF-05** A project cannot reach stage 13 (Execution Started) without an accepted quotation and the agreed initial payment, except under an authorised exception. [CONFIRMED, WD §10 Rule 1]
- **FR-WF-06** A project cannot reach stage 13 without an assigned primary supervisor. [CONFIRMED, WD Rule 4]
- **FR-WF-07** A project cannot reach stage 20 without a recorded quality inspection. [CONFIRMED, WD Rule 5, D9]
- **FR-WF-08** Stage 4 (site inspection completed) shall be recorded before stage 5/6 work is treated as based on site facts. [ASSUMPTION — WD orders them this way; confirm whether a quotation may ever be prepared without a site visit, e.g. small individual jobs]
- **FR-WF-09** The workflow shall be visible on the dashboard. [CONFIRMED, WD §6]

**Acceptance criteria**
- AC-WF-1: For any project, staff with permission can see which of the 20 stages it is in.
- AC-WF-2: The customer sees only the visible groups above and never stages 2, 5, 6, 12, 15.
- AC-WF-3: Starting execution on a project with no accepted quotation or no initial payment is refused, unless an authorised exception is recorded.
- AC-WF-4: Starting execution on a project with no primary supervisor is refused.
- AC-WF-5: Closing a project with no recorded inspection is refused.

---

## 5. Functional requirements by module

### 5.1 Customer and enquiry management (WD §2A, §7)
- **FR-CUS-01** Admin can receive an enquiry and register customer details, including on behalf of the customer. [CONFIRMED, WD §2A]
- **FR-CUS-02** Admin can create and maintain a customer profile and record the customer's requirements. [CONFIRMED]
- **FR-CUS-03** Customers can also submit an enquiry themselves in the web/app. [EXISTING BEHAVIOUR — CONFIRM for the new operating model; customer-app launch scope is itself pending, see 12.2]
- **FR-CUS-04** Admin can keep a record of customer communication. [CONFIRMED, WD §2A] Required content of the record (calls, notes, messages) is [PENDING — see 12.3].
- **FR-CUS-05** Admin can update customers on project progress. [CONFIRMED, WD §2A; limited to customer-visible information, Section 6]
- **FR-CUS-06** A customer can have multiple enquiries/projects over time and the history is retained. [ASSUMPTION]

AC-CUS-1: Admin creates a customer and an enquiry without the customer using the software; the customer later signs in and sees it.
AC-CUS-2: A customer-submitted enquiry appears to Admin as "New Enquiry" (stage 1).

### 5.2 Site visit management (WD §2B; D7)
- **FR-SV-01** Admin schedules a site visit, assigns the visiting supervisor or technical person, and records the date/time. [CONFIRMED]
- **FR-SV-02** The visitor records measurements, photographs/videos, customer requirements and an inspection report; these are uploaded to the software. [CONFIRMED, WD §2B]
- **FR-SV-03** Marking the visit complete is Stage 4; technical requirements are then forwarded to quotation/design. [CONFIRMED]
- **FR-SV-04** The customer sees only: date, time, visitor name and status. Measurements, photos, videos, reports remain internal. [CONFIRMED, D7]
- **FR-SV-05** The customer cannot reschedule or cancel a visit in the software; changes go through Admin. [CONFIRMED, D7]

AC-SV-1: Customer's view of a visit shows exactly date, time, visitor and status — nothing else.
AC-SV-2: A visit cannot be marked complete without an inspection report. [ASSUMPTION]

### 5.3 Quotation management (WD §2C; D2, D3)
- **FR-QUO-01** Admin **owns** the quotation: prepares, prices, verifies, sends, follows up, and updates its status. [CONFIRMED, D2, WD §2C]
- **FR-QUO-02** Supervisor, technical team and professionals may provide **estimate inputs** (e.g. quantities, materials, labour estimate). They cannot create, edit commercially, or send a quotation. [CONFIRMED, D2, D20d]
- **FR-QUO-03** Costing shall cover: estimated material cost, labour charges, transportation and additional expenses, company margin, discount. [CONFIRMED, WD §2C steps 2–5]
- **FR-QUO-04** Admin verifies the quotation against **company pricing rules** before sending. [CONFIRMED, WD §2C step 7] The content of the pricing rules is [PENDING — 12.1].
- **FR-QUO-05** Exceptions require **Director approval** before the quotation can be sent: (a) discount above the limit; (b) margin below the minimum; (c) special commercial terms or credit. [CONFIRMED, D3a] Whether a high quotation total alone should also require Director approval was not selected as a trigger and has **not been explicitly confirmed either way**. [PENDING — 12.2]
- **FR-QUO-06** Limits are **configurable values**: maximum discount %, minimum margin, and any other commercial limit. **To be supplied.** No default is assumed. [PENDING]
- **FR-QUO-07** A quotation has line items. Customer can accept or reject. [EXISTING BEHAVIOUR — CONFIRM; customer approval itself is implied by WD §2C steps 8–9]
- **FR-QUO-08** A quotation can be revised; previous versions are kept. [ASSUMPTION — needed for change orders (D10) and "revised quotation" in WD Rule 2; confirm]
- **FR-QUO-09** A quotation can be delivered to the customer as a document (PDF). [ASSUMPTION — WD §7 module lists "quotation PDF"; confirm]
- **FR-QUO-10** Accepted quotation triggers project creation (see 5.4). [CONFIRMED, WD §2D]
- **FR-QUO-11** Admin follows up pending quotations; pending ones appear on the dashboard. [CONFIRMED, WD §2C step 9, §7]

AC-QUO-1: A supervisor cannot send or price a quotation; they can only add estimate inputs.
AC-QUO-2: A quotation outside configured limits cannot be sent until the Director has approved it; approver and time are recorded.
AC-QUO-3: A quotation inside limits can be sent by Admin without Director approval.
AC-QUO-4: Changing a limit setting affects only quotations prepared afterwards. [ASSUMPTION]

### 5.4 Project management (WD §2D)
- **FR-PRJ-01** On accepted quotation (and subject to advance payment, FR-WF-05) Admin creates a project with a unique project ID in the style `GV-2026-001`. [CONFIRMED format example, WD §9] Exact numbering rules [PENDING].
- **FR-PRJ-02** Admin converts the quotation into a project, assigns the primary supervisor, and creates a timeline with planned start/end dates. [CONFIRMED]
- **FR-PRJ-03** Admin divides the project into tasks with deadlines and assigns responsibility. [CONFIRMED, WD §2D]
- **FR-PRJ-04** Admin monitors daily progress, tracks delayed activities, updates status, and escalates problems to the Director. [CONFIRMED]
- **FR-PRJ-05** No project may be left unmonitored; the system shall make inactive projects visible to Admin. [CONFIRMED intent, WD §2D] Definition of "inactive" [PENDING — 12.3].

AC-PRJ-1: Accepting a quotation does not by itself start execution; it requires the advance payment.
AC-PRJ-2: Every project shows its project ID, customer, location, primary supervisor, planned dates and current stage.

### 5.5 Workforce and supervisor management (WD §3; D13, D20d)
- **FR-WRK-01** Each project has **exactly one primary supervisor**. Admin may add **additional supervisors**. [CONFIRMED, D13]
- **FR-WRK-02** Additional supervisors have the **same operational powers** as the primary (file reports, inspections, record work). The **primary is accountable** in performance metrics. [CONFIRMED, D13a]
- **FR-WRK-03** A supervisor can manage **many projects** at once. [CONFIRMED, D13]
- **FR-WRK-04** Skilled workers (carpenter, electrician, plumber, painter, POP, aluminium, glass, tile, modular kitchen — WD §3) are kept as **records** with name, trade and type (**employee** or **contractor**). They have **no login**. [CONFIRMED, D20d-1, D20d-3] Other fields (phone etc.) [ASSUMPTION].
- **FR-WRK-05** Several workers can be assigned to one project; the Supervisor records who worked, **attendance** and **material shortages** on their behalf. [CONFIRMED, D20d-1]
- **FR-WRK-06** Workers report to the Supervisor for routine execution, not to Admin. [CONFIRMED, WD §3]
- **FR-WRK-07** Admin can see supervisor workload (projects per supervisor). [CONFIRMED, WD §7 "Supervisor Management"]
- **FR-WRK-08** Existing professional logins, self-posted portfolios and professional ranking/matching are not part of the new operating model. [CONFIRMED direction, D20d-1/2] Handling of the existing feature is a Stage 4 matter.

AC-WRK-1: A project cannot be started without a primary supervisor.
AC-WRK-2: Adding an extra supervisor lets that person act on the project; the project's performance metrics still count against the primary supervisor.
AC-WRK-3: Worker records can be marked employee or contractor, and a worker record cannot be used to sign in.
AC-WRK-4: A supervisor can record daily attendance of workers for a project they belong to.

### 5.6 Task management and material management (WD §2D, §2E, §7; D8)
**Tasks**
- **FR-TSK-01** Daily tasks and deadlines exist per project; the Supervisor prepares daily schedules and assigns daily activities. [CONFIRMED, WD §3]
- **FR-TSK-02** A task has a deadline and a done/not-done state; tasks past deadline and not done make a project delayed (D14). [CONFIRMED]

**Materials** (lighter scope, D8)
- **FR-MAT-01** Per project, record: material requirement, supplier, quoted amount, paid amount, delivery status. [CONFIRMED, D8]
- **FR-MAT-02** Supervisor identifies requirements and reports shortages; Admin procures and tracks purchase and delivery. [CONFIRMED, WD §4]
- **FR-MAT-03** **Excluded:** stock/inventory levels. **Deferred (not in first scope):** consumption and wastage recording. [CONFIRMED, D8; WD §2E lists consumption/wastage — consciously deferred]

- **FR-MAT-04** **Supplier quotation collection:** Admin obtains material quotations from suppliers and records them against the project's material requirement (WD §2E, "Obtain material quotations"). [CONFIRMED, WD §2E] This does not add a supplier-comparison or purchase-order system; any such need is [PENDING]. The "quoted amount" in FR-MAT-01 is the recorded result of this step.
- **FR-MAT-05** **Material quality verification:** the Supervisor checks material quality on delivery or use and records the result (WD §3, item 8: "Check material quality"). Admin can see the result. [CONFIRMED that the supervisor checks quality, WD §3; how the check is recorded (pass/fail, notes, photo) is [PENDING]]. Quality *inspection of the finished work* is separate (5.11).
- **FR-MAT-06** Admin verifies material availability and coordinates delivery with the supervisor, and delivery records are kept (WD §2E). [CONFIRMED, WD §2E; covered by the delivery status in FR-MAT-01]

AC-MAT-1: For any project Admin can see each required material, its supplier, quoted/paid amount and delivery status.
AC-MAT-2: The system provides no stock-balance or inventory screen.
AC-MAT-3: Admin can record at least one supplier quotation for a project's material requirement and see it next to the quoted/paid amount.
AC-MAT-4: A supervisor can record a material quality check result against a delivered material, and Admin can view it. The customer cannot (stage 12 is internal).

### 5.7 Daily reporting and progress (WD §9; D6)
- **FR-RPT-01** Every active project shall have a daily progress report submitted by its Supervisor. [CONFIRMED, WD §9]
- **FR-RPT-02** Report fields: Project ID, Customer name, Site location, Supervisor, Today's work, Work completed (percentage/quantity), Pending work, Material required, Issues faced, Photographs (before/after), Next-day plan. [CONFIRMED, WD §9]
- **FR-RPT-03** Admin reviews each report and updates the project dashboard; if a report is missing Admin follows up. [CONFIRMED, WD §9]
- **FR-RPT-04** The full report is **internal**. [CONFIRMED, D6]
- **FR-RPT-05** Admin writes/approves a short **customer update** with photos from the report; only this reaches the customer. [CONFIRMED, D6]
- **FR-RPT-06** A missed daily report is tracked (for the filed-% KPI and Admin follow-up) but is **not** a delay trigger. [CONFIRMED, D14, D15]
- **FR-RPT-07** The Supervisor takes daily **photographs and videos** of the work (WD §3, item 10). Videos can be attached to the daily report alongside photographs. [CONFIRMED that supervisors take videos, WD §3; attachment to the report is an ASSUMPTION because the WD §9 report lists photographs only] Videos stay internal unless Admin publishes them in a customer update (same rule as FR-RPT-04/05). [ASSUMPTION] Size, length and storage limits [PENDING — Stage 4].

AC-RPT-1: The customer never sees any field of the internal report unless Admin has published it as a customer update.
AC-RPT-2: Admin can list active projects with no report for today.
AC-RPT-3: A supervisor can attach both photographs and a video to a daily report; neither is visible to the customer unless Admin publishes it.

### 5.8 Payment management (WD §2F, §10; D5)
- **FR-PAY-01** Payments follow the approved quotation and its terms. [CONFIRMED, WD §2F]
- **FR-PAY-02** Admin generates payment requests for: booking amount; material procurement payment; execution milestone payment; final payment. [CONFIRMED, WD §2F]
- **FR-PAY-03** The customer sees payment requests and receipts in web/app and pays **outside** the software. No gateway. [CONFIRMED, D5]
- **FR-PAY-04** Admin **records** each payment against a project ID **with proof**. [CONFIRMED, D5, WD Rule 3]
- **FR-PAY-05** Payments **above the threshold** must be **verified by the Director**; the person who recorded may not verify the same payment (**four-eyes**). [CONFIRMED, D5a, D5b]
- **FR-PAY-06** Payments at or below the threshold are accepted on Admin's recording with proof, without Director verification. [CONFIRMED, D5b] Whether "at" the threshold is inside or outside the limit [PENDING — wording to confirm with the value].
- **FR-PAY-07** The threshold is a **configurable value, to be supplied**. [PENDING]
- **FR-PAY-08** Admin follows up outstanding payments. [CONFIRMED, WD §2F]
- **FR-PAY-09** Admin **cannot** change payment terms or grant extra credit without approval; this requires Director permission. [CONFIRMED, WD §2F, D5a]
- **FR-PAY-10** Every payment is recorded against a project ID; no undocumented payment. [CONFIRMED, WD Rule 3]
- **FR-PAY-11** Refunds are not discussed in WD or decisions. [PENDING — 12.3]
- **FR-PAY-12** Only Admin recording payments is confirmed. Whether another duty (e.g. an "Accounts & Billing" duty) may also record payments is not confirmed. [PENDING — 12.2]

AC-PAY-1: A payment above the threshold stays "recorded, awaiting verification" until the Director verifies; it is not counted as paid before then. [ASSUMPTION on counting rule; see 12.3]
AC-PAY-2: The same person cannot both record and verify one payment.
AC-PAY-3: A payment cannot be saved without a project ID and proof.
AC-PAY-4: The customer can open a payment request and a receipt on their own project and cannot see other customers' payments.
AC-PAY-5: Changing the threshold requires the permission reserved for it and is audit-logged. [ASSUMPTION]

### 5.9 Complaints (WD §7; D17)
- **FR-CMP-01** A customer submits a complaint (text and photos) in web/app against their project. [CONFIRMED]
- **FR-CMP-02** Admin assigns it to a staff member, records the resolution, and can escalate to the Director. [CONFIRMED]
- **FR-CMP-03** The customer sees the complaint's status. [CONFIRMED]
- **FR-CMP-04** Target response times / deadlines for complaints [PENDING — 12.3].

AC-CMP-1: Customer can submit with text and at least one photo and later see "open / in progress / resolved" (exact status names [ASSUMPTION]).
AC-CMP-2: An escalated complaint is visible to the Director.

### 5.10 Change orders / additional work (WD §2, §10 Rule 2; D10)
- **FR-CO-01** Supervisor may only **report the need** for additional work; cannot approve charges, alter designs or promise dates. [CONFIRMED]
- **FR-CO-02** Admin prepares a change order / revised quotation with cost, and records its commercial impact. [CONFIRMED]
- **FR-CO-03** The customer approves in web/app **or** Admin records the approval with a note/proof. [CONFIRMED]
- **FR-CO-04** Work on the additional scope is **blocked until approval is recorded**. [CONFIRMED]
- **FR-CO-05** Change orders that breach discount/margin/terms limits follow the same Director-exception rule as quotations. [ASSUMPTION — consistent with D3a; confirm]

AC-CO-1: A supervisor can submit an "additional work needed" report but cannot attach a price or approve it.
AC-CO-2: Additional work cannot be marked started before an approval (customer or Admin-recorded with proof) exists.

### 5.11 Quality inspection and project closure (WD §2G, §10 Rule 5; D9)
- **FR-QI-01** Supervisor performs quality inspection(s) and, at the end, files a completion report. [CONFIRMED]
- **FR-QI-02** Admin verifies the inspection and pending work. [CONFIRMED]
- **FR-QI-03** Customer confirms completion in web/app, or Admin records it. [CONFIRMED]
- **FR-QI-04** Final payment request is generated and collected; project is closed only after the above. [CONFIRMED]
- **FR-QI-05** Admin records customer feedback and keeps project photographs and records. [CONFIRMED, WD §2G]
- **FR-QI-06** No per-project Director sign-off is required for closure. [CONFIRMED, D9]
- **FR-QI-07** Quality checklist content, defect/rework tracking: WD lists "inspection checklist and defect reporting". Checklist content [PENDING — 12.3]. Rework-% metrics are deferred (D15).
- **FR-QI-08** Who may mark an inspection "passed": confirmed as Supervisor files, Admin verifies. [CONFIRMED]
- **FR-QI-09** **Workplace cleanliness and safety:** the Supervisor ensures the workplace is clean and safe, and records cleanliness/safety observations or incidents for the project (WD §3, item 14; workers also maintain site cleanliness, WD §3). [CONFIRMED that this is a supervisor responsibility, WD §3; what is recorded (checklist, incident log, photos) and any reporting duty to Admin/Director are [PENDING]]
- **FR-QI-10** **Customer inspection arrangement:** Admin arranges the customer's inspection of the completed work after verifying pending work (WD §2G, "Arrange customer inspection"). The customer sees the inspection date/time and outcome status as part of stages 16–18. [CONFIRMED for Admin arranging, WD §2G; customer-facing detail is an ASSUMPTION consistent with D16 and with the site-visit visibility rule D7]

AC-QI-1: Closure is refused until an inspection exists, Admin has verified it, and customer confirmation (or Admin-recorded confirmation) exists.
AC-QI-2: Closure does not require a Director action.
AC-QI-3: After closure, project photographs and records remain viewable by authorised staff.
AC-QI-4: A supervisor can record a cleanliness/safety observation against a project; Admin can see it.
AC-QI-5: Admin can schedule a customer inspection for a project; the customer sees its date, time and status.

### 5.12 Supervisor working surface (D12)
- **FR-SUP-01** Supervisors use a mobile-friendly web page in a phone browser; no app-store app. [CONFIRMED]
- **FR-SUP-02** It lets a supervisor see assigned projects, tasks, and submit the daily report, attendance, shortages, inspections, change-need reports and photos. [CONFIRMED in substance, from WD §3 and D12/D20d]
- **FR-SUP-03** Whether it is a separate site or a section of the admin dashboard with limited permissions is [PENDING — Stage 4]; D1 permits either.

AC-SUP-1: A supervisor can submit a complete daily report from a phone browser.

### 5.13 Dashboard, KPIs and reports (WD §7, §12; D11, D14, D15)
Five essential indicators [CONFIRMED, WD §7]:

| Indicator | Definition | Status |
|---|---|---|
| Active Projects | Projects currently running | Definition of "running" (which stages count) **[PENDING]** |
| Delayed Projects | Today is after planned end date **or** any task past deadline and not done | [CONFIRMED, D14] |
| Pending Quotations | Quotations sent and not yet approved by customer | Counts which states **[PENDING-minor]**; today's DRAFT/SENT counting not assumed |
| Pending Payments | Outstanding amount of verified-due payment requests not yet paid | [ASSUMPTION — "to confirm", D14 note] |
| Supervisor Performance | On-time task % and daily-report-filed %, credited to the primary supervisor | [CONFIRMED, D15, D13a] |

- **FR-DSH-01** One shared dashboard; Director and Admin differ by permission. [CONFIRMED, D11]
- **FR-DSH-02** The 20-stage pipeline is visible. [CONFIRMED, WD §6]
- **FR-DSH-03** Reports & Analytics: revenue, expenses, pending payments, project performance. [CONFIRMED as list in WD §7; formulas **not defined — [PENDING]**, no formula shall be invented]
- **FR-DSH-04** Role KPIs in WD §12 (Admin: updates, quotation turnaround, payment collection; Supervisor; Professionals; Procurement; Director) are recorded as business intent; **formulas and targets not defined**. [PENDING, 12.3]

AC-DSH-1: A project with a task past its deadline and not done appears under Delayed Projects.
AC-DSH-2: A project missing only a daily report does not appear under Delayed Projects.
AC-DSH-3: A supervisor's score is shown for the primary supervisor of each project; additional supervisors do not dilute it.

### 5.14 Customer communication (WD §5; D18, D19)
- **FR-COM-01** Channels: **in-app, push, email** for key events. **No WhatsApp, no SMS.** [CONFIRMED, D19] "Key events" list [PENDING — 12.3]; at least: site visit scheduled, quotation sent, payment request, change order for approval, project update, complaint status. [ASSUMPTION]
- **FR-COM-02** A customer-facing message displays a **functional team label** (e.g. "Accounts & Billing Team"). [CONFIRMED, D18]
- **FR-COM-03** The system records the **actual staff member** who sent it; this is internal. [CONFIRMED, D18]
- **FR-COM-04** Labels are functional; no fictitious employees or departments. [CONFIRMED, WD §5]
- **FR-COM-05** The seven WD labels (General — Customer Relationship/Admin Team; Quotation & pricing — Estimation & Commercial Team; Project updates — Project Coordination Team; Technical queries — Technical Team; On-site execution — Assigned Project Supervisor; Payment follow-up — Accounts & Billing Team; Complaints — Customer Support Team) are the starting label set. [CONFIRMED as WD proposal]
- **FR-COM-06** The Director is an escalation authority and is not the routine customer contact. [CONFIRMED, WD §5]
- **FR-COM-07** **SMS for login OTP is a separate, unresolved decision.** D19 (no SMS, no WhatsApp) was confirmed for **customer communication notifications** (messages about visits, quotations, payments, updates, complaints). It did **not** decide whether SMS may be used for **login or verification codes**. The existing backend sends OTP emails through Brevo. No SMS OTP is in scope unless the business explicitly decides it. [PENDING — 12.2]

AC-COM-1: Every customer-visible message shows a team label and, internally, a named sender can be looked up.
AC-COM-2: No customer notification is sent through WhatsApp or SMS.
AC-COM-3: No SMS verification code is sent until the separate login-OTP decision (FR-COM-07) is recorded.

### 5.15 Design showcase (D20d-2)
- **FR-SHW-01** Admin uploads and publishes showcase designs on behalf of Grihvasu. Customers see company work, not individual professionals' profiles. [CONFIRMED]
- **FR-SHW-02** Showcase items are never directly purchasable; prices come only from a quotation. [EXISTING BEHAVIOUR — CONFIRM; today's software rule, not explicitly approved for the new model]

AC-SHW-1: A showcase item can be published only by a staff member with the showcase permission.

### 5.16 Audit and accountability (WD §10; Section 8 of discovery)
- **FR-AUD-01** The following shall leave a record of who and when: quotation send/approve; Director exception approval; payment record and verification; payment-term or credit change; change-order approval; assignment of supervisors; project closure; threshold/limit changes. [ASSUMPTION — required to make the "no payment without documentation" and approval rules provable; scope to confirm]

### 5.17 Approved designs, technical drawings and specifications (WD §1, §3, §11; D2, D10)
Source: WD gives the Design & Technical function responsibility for "design, measurements, drawings and technical specifications" (WD §1), lists an Interior Design Professional for "designs, layouts and technical drawings" (WD §11), requires the Supervisor to "understand the approved quotation and design" and ensure work "follows approved designs and specifications" (WD §3), and forbids the Supervisor from changing approved designs (WD §3). The earlier draft had no requirement for this.

- **FR-DES-01** Each project can hold its **designs, layouts and technical drawings** as uploaded files. [CONFIRMED that the function exists, WD §1/§11; file handling detail is Stage 4]
- **FR-DES-02** Each project can hold its **technical specifications** (materials, finishes, dimensions, trade requirements). [CONFIRMED, WD §1]
- **FR-DES-03** A design or specification set can be marked **approved**. Execution follows the approved set; the Supervisor can view it but cannot change it. [CONFIRMED that approved designs exist and the Supervisor cannot alter them, WD §3]
- **FR-DES-04** **Who approves a design** (customer, Admin, Director, or a combination) and **whether design approval is required before execution** are not defined in WD or in the decisions. [PENDING — 12.2]
- **FR-DES-05** **Version and history:** where a design or specification is revised, earlier versions are kept with who changed it and when. A change to an approved design after execution has started goes through Admin and, where needed, the Director, and — if it has a cost — the change-order process (5.10). [ASSUMPTION for version history, "where applicable"; the rule that the Supervisor cannot change approved designs is CONFIRMED, WD §3]
- **FR-DES-06** Technical drawings and specifications are **internal**. Whether the customer sees the approved design, and in what form, is not decided. [PENDING — 12.2; Section 6 treats them as internal until decided]
- **FR-DES-07** Designs, drawings and specifications are entered by staff holding the technical/design duty, or by Admin on their behalf. The "Interior Design Professional" in WD §11 is **not** assumed to be a worker record without login or a staff account; which one is [PENDING — 12.2] (D1 allows a staff account with a technical duty).
- **FR-DES-08** Design and specification inputs for pricing are **estimate/technical inputs** only; Admin still owns the quotation (D2). [CONFIRMED, D2]

AC-DES-1: Admin or a staff member with the technical duty can attach drawings and specifications to a project and mark a set approved.
AC-DES-2: A supervisor assigned to the project can view the approved set but cannot edit or replace it.
AC-DES-3: When a design is revised, the earlier version remains viewable with author and date. [ASSUMPTION]
AC-DES-4: A customer cannot see drawings or specifications until the visibility decision (FR-DES-06) is recorded.

### 5.18 Privacy and data protection (PDP §5 "Privacy"; WD not applicable)
Source: PDP §5 lists "consent, account deletion and data retention; check DPDP Rules obligations and dates". `docs/business/REAL_BUSINESS_DATA_REQUIREMENTS.md` (earlier audit) records that the Privacy Policy and Terms pages were placeholders. **No legal conclusion is made here; every item below needs legal validation before real customer data is stored in production.**

- **FR-PRV-01** **Consent:** the system records the customer's consent to collect and use their personal data (what was agreed, when, and which policy version) when they register or submit an enquiry. [PENDING — legal validation of wording and when consent is required]
- **FR-PRV-02** **Account deletion:** a customer can request deletion of their account and personal data. Records Grihvasu may have to keep (for example payment, tax or contractual records) are retained as legally required, and the customer is told what is kept. [PENDING — legal validation of what must be kept and for how long]
- **FR-PRV-03** **Data retention:** a retention period is defined for each category of data (customer profile, enquiries, project records and media, payment records, complaints, audit records, backups). **No periods are proposed here.** [PENDING — business and legal decision]
- **FR-PRV-04** **Applicable Indian data-protection obligations:** the obligations under the Digital Personal Data Protection Act, 2023 and its Rules (including any commencement dates), and any other applicable law, are checked by a qualified person before production launch. [PENDING — legal validation; the PDP itself says "check DPDP Rules obligations and dates"]
- **FR-PRV-05** A Privacy Policy and Terms of Service with real, approved wording are published and linked wherever the customer agrees to them. [PENDING — business input; see `REAL_BUSINESS_DATA_REQUIREMENTS.md`]
- **FR-PRV-06** Private customer and site photographs/videos are visible only to authorised staff and the owning customer (Section 6). [CONFIRMED principle; PDP §3 "keep private customer room photos access-controlled"]
- **FR-PRV-07** Deletion and retention rules must also be considered for backups and for media held by third-party providers. [PENDING — Stage 4 with legal input]

AC-PRV-1: A customer's consent is stored with date and policy version. [after FR-PRV-01 is validated]
AC-PRV-2: A deletion request is logged and handled according to the approved retention rules. [after FR-PRV-02/03 are decided]
AC-PRV-3: No production launch with real customer data occurs before FR-PRV-04 has been validated.

---

## 6. Customer visibility and internal-only information

| Information | Customer sees? | Basis |
|---|---|---|
| Own profile, enquiry, project | Yes | — |
| Visible stage groups (Section 4.2) | Yes | D16 |
| Stages 2, 5, 6, 12, 15 | **No** | D16 |
| Site visit date, time, visitor, status | Yes | D7 |
| Measurements, site photos/videos, inspection report | **No** | D7 |
| Quotation (sent) and its accept/reject | Yes | existing, D2 |
| Costing breakdown, margins, estimate inputs, pricing rules | **No** [ASSUMPTION — customer sees the quotation, not internal margin] | D2 |
| Payment requests and receipts | Yes | D5 |
| Verification status / Director verification detail | Not specified [PENDING] | — |
| Assigned primary supervisor | Yes | D20d-4, D16 stage 11 |
| Trades on site | Yes | D20d-4 |
| Individual worker names, contractor/employee type, attendance | **No** | D20d-4 |
| Full daily report | **No** | D6 |
| Admin-approved customer update with photos | Yes | D6 |
| Material procurement details | **No** | D16 stage 12 |
| Quality inspection details | **No** | D16 stage 15 |
| Drawings, technical specifications, design versions | **No** until decided [PENDING FR-DES-06] | WD §3 |
| Supplier quotations, material quality checks | **No** | D16 stage 12 |
| Cleanliness/safety observations | **No** [ASSUMPTION] | — |
| Videos from daily reports | **No**, unless Admin publishes in a customer update [ASSUMPTION] | D6 |
| Customer inspection date, time, status | Yes [ASSUMPTION] | D16 stages 16–18 |
| Change order and its cost (for approval) | Yes | D10 |
| Complaint and its status | Yes | D17 |
| Actual staff sender of a message | **No** (label shown) | D18 |
| Escalations to the Director | **No** [ASSUMPTION] | D17 |

**FR-VIS-01** Customer-facing views shall be built only from the "Yes" rows. All other data is staff-only. [CONFIRMED principle]

---

## 7. Business rules, approvals, permissions and exceptions

### 7.1 The five rules (WD §10) [CONFIRMED]
1. **No work without an approved quotation** (and agreed initial payment), except where an authorised exception applies.
2. **No additional work without approval** (change order approved and impact recorded).
3. **No payment without documentation** (recorded against a project ID, with proof).
4. **No project without a supervisor** (primary supervisor assigned).
5. **No project closure without quality inspection** (completion report; Admin coordinates acceptance and payment).

### 7.2 Approval matrix
| Action | Who acts | Approval | Basis |
|---|---|---|---|
| Prepare and send quotation within limits | Admin | None | D2, D3 |
| Quotation outside limits (discount / margin / special terms) | Admin prepares | **Director approves** | D3a |
| Change order within limits | Admin | Customer approval (or Admin-recorded) | D10 |
| Change order outside limits | Admin | Director + customer [ASSUMPTION] | D3a |
| Record payment | Admin | — | D5a |
| Verify payment above threshold | Director | — (cannot be the recorder) | D5a, D5b |
| Payment at or below threshold | Admin | None beyond proof | D5b |
| Change payment terms / extra credit | Director only | — | WD §2F, D5a |
| Start work without approved quotation/advance | Authorised exception | Who authorises **[PENDING]** | WD Rule 1 |
| Additional charges | Admin | Never Supervisor | WD §3 |
| Design change / completion-date promise | Admin (Director where needed) | Never Supervisor alone | WD §3 |
| Close project | Admin after verified inspection and customer confirmation | No Director sign-off | D9 |
| Complaint escalation | Admin | Director receives | D17 |

### 7.3 Configurable values (none supplied — do not hard-code or assume)
| Value | Used for | Status |
|---|---|---|
| Maximum discount percentage | Quotation / change-order exception | **To be supplied** |
| Minimum permitted project margin | Quotation / change-order exception | **To be supplied** |
| Payment verification threshold | Director verification | **To be supplied** |
| Other commercial limits needing management approval | Special terms/credit etc. | **Pending business decision** |

---

## 8. User scenarios and acceptance criteria (end to end)

**S1 — Enquiry to confirmed project.** Customer submits an enquiry (stage 1). Admin records requirements (2), schedules a site visit and assigns a supervisor (3). Supervisor visits and uploads measurements and report (4). Technical team and supervisor give estimate inputs (5). Admin prepares the quotation (6) within limits and sends it (7). Customer accepts (8). Admin requests and records the advance (9); project confirmed (10); primary supervisor assigned (11).
*Acceptance:* each step is recorded with actor and time; customer sees only the visible stages; execution cannot start before step 11 and the advance.

**S2 — Quotation needing Director approval.** Admin prepares a quotation with a discount above the limit. The system holds it; the Director approves; Admin sends.
*Acceptance:* unsent until approval; approver and time recorded; Admin cannot self-approve unless Admin also holds the approval permission by explicit grant [PENDING — see 12.2].

**S3 — Execution and daily reporting.** Supervisor starts execution (13), records workers present, tasks, daily report with photos (14). Admin reviews, publishes a short customer update. One day no report is filed; Admin follows up; the project is not marked Delayed for that alone.
*Acceptance:* customer sees only the published update; filed-% KPI reflects the missed report.

**S4 — Additional work.** A customer asks the supervisor for an extra wardrobe. Supervisor reports the need. Admin creates a change order with cost. Customer approves in the app (or Admin records approval with proof). Work then proceeds.
*Acceptance:* the extra work cannot be started before approval; supervisor never sees or sets the price.

**S5 — Payments above the threshold.** Admin records a milestone payment with a receipt; it exceeds the threshold; the Director verifies. A second payment below the threshold is accepted on Admin's recording.
*Acceptance:* the Director cannot verify a payment they recorded; the customer sees the receipt.

**S6 — Complaint.** The customer submits a complaint with photos. Admin assigns it, records the resolution, or escalates to the Director. Customer sees its status.

**S7 — Closure.** Supervisor files a completion report and inspection (15/16). Admin verifies and lists pending work. Customer confirms completion (or Admin records it). Final payment requested (17), recorded and (if above threshold) verified. Completed (18), feedback (19), closed (20).
*Acceptance:* project cannot be closed with any step missing; Director sign-off is not required.

**S8 — Multi-supervisor project.** Admin adds a second supervisor. Either files that day's report. The delay and filed-% metrics are attributed to the primary.

**S9 — Staff with several duties.** One employee holds Admin and Estimation duties; they perform both with one login.

---

## 9. Transition from mock data

- **FR-MIG-01** Existing bookings, quotations and related records are **mock/test data**, not genuine business records. [CONFIRMED, D20a]
- **FR-MIG-02** New operations use **only the new workflow**; there is **no dual-workflow support**. [CONFIRMED, D20a]
- **FR-MIG-03** Mock records shall **not be migrated** as real records. Useful mock data may be retained **separately** as development/test fixtures. [CONFIRMED, D20a]
- **FR-MIG-04** Production starts from the approved structure plus necessary initial configuration only (e.g. service categories, first Director/Admin account). Demo accounts, demo designs and any seeded sample credentials must not reach production. [CONFIRMED principle, D20b; exact configuration list [PENDING]]
- **FR-MIG-05** Nothing is deleted or modified in the existing database during discovery/requirements. [CONFIRMED]
- **FR-MIG-06** Existing business bookings and quotations are mock/test records, not genuine customer transactions. However, this does **not** mean every table or record in the current Neon database is disposable; the actual Neon projects, databases, branches, users, configuration and record contents must be inventoried before any cleanup, reset or production provisioning. [BUSINESS DATA STATUS CONFIRMED; INFRASTRUCTURE INVENTORY VERIFICATION PENDING]

---

## 10. Environments and deployment plan reference

### 10.1 Confirmed environment requirements

- **FR-ENV-01** Two **separate databases** are planned: **Staging** (development, testing and validation) and **Production** (genuine customer and business data). They are **planned and not yet provisioned**. [CONFIRMED, D20b]
- **FR-ENV-02** Production data is never used for development or testing. [CONFIRMED]
- **FR-ENV-03** Staging and production use separate credentials and independent connection configuration. [CONFIRMED]
- **FR-ENV-04** Mock data is never automatically copied into production. [CONFIRMED]
- **FR-ENV-05** Approved database structure changes must be deployable consistently to both environments. [CONFIRMED]
- **FR-ENV-06** Staging must be technically unable to connect to the production database. [CONFIRMED intent; enforcement mechanism is Stage 4]
- **FR-ENV-07** Production bootstrap content and the current-database inventory are governed by **FR-MIG-04** and **FR-MIG-06** (Section 9); they are not repeated here.

### 10.2 Infrastructure: what exists today, and what the deployment plan proposes

This section separates four things: **existing** infrastructure (found in the repositories), **proposed** infrastructure (from the Production Deployment Plan, PDP), **confirmed requirements** (Section 10.1 and the decisions register) and **decisions requiring approval** (10.4 and Section 12). Nothing proposed here is approved or provisioned.

#### 10.2.0 Existing infrastructure today (found by reading the repositories; live service state not verified)

| Component | What the repositories show | Notes |
|---|---|---|
| Backend | Spring Boot 3.3, Java 21, `Dockerfile` in the repo; `render.yaml` Blueprint for **Render** (Docker, free plan, health check `/actuator/health`, secrets set in Render) | Whether the Render service is live and which plan it actually uses was not checked |
| Database | One **Neon** PostgreSQL, schema owned by Flyway (V1–V45) | V21 gap: see 10.4. Neon project inventory: FR-MIG-06 |
| Admin dashboard | React/Vite single-page app; `vercel.json` (single-page rewrite) → configured for **Vercel** | Only CI found anywhere: a "keep-backend-warm" GitHub workflow in this repo |
| Customer website | **Server-side Next.js 16.5.1** application (App Router); `vercel.json` present; no static-export setting and no Cloudflare/OpenNext configuration | It also has its own PostgreSQL access (`pg` dependency, `db/website_auth` folder) for website sign-in/session data. **Which database it connects to was not verified** and must be included in the Neon inventory |
| Customer mobile app | Expo / React Native app calling the backend directly | No store release pipeline found |
| Media | Cloudinary (backend integration) | Existing |
| Email | Brevo (OTP emails) | Existing |
| Push | Expo push notifications | Existing |
| Sign-in | Email/password with JWT, Google sign-in, admin email OTP | Existing |
| Monitoring | Spring Boot Actuator health endpoint; application logs written by the app | No Sentry or Cloud Logging dependency found |
| Backups | No backup tooling found in the repositories | Neon-side backup settings were **not inspected** |
| **Not present today** | Google Cloud Run, Cloudflare hosting, Expo EAS build/release pipeline, GitHub Actions deploy pipeline, Secret Manager, Sentry, Cloud Logging, Resend, MSG91, Supabase | These appear only in the PDP |

#### 10.2.1 Proposed application and hosting topology (PDP)

| Component | PDP proposal | Status / qualification |
|---|---|---|
| Backend | Dockerised Spring Boot modular monolith on Google Cloud Run, initially Singapore, request-based billing; initial planning size 1 vCPU / 1 GiB and maximum 3 instances as a cost guard | [PLANNING BASELINE — validate at Stage 4; see scheduled-job risks in 10.2.7] |
| Database | Neon PostgreSQL; separate Staging project/database on Free plan and Production project/database on Launch plan; Singapore region proposed for both. PDP notes Neon lists no India region and that the Launch plan has **no uptime SLA** | [PLANNING BASELINE — validate current regions, pricing, limits and availability at Stage 4] |
| Customer website | PDP assumes "Cloudflare static hosting". **This assumption does not match the application:** the customer website is a server-side Next.js app, not a static export, and has its own database access (see 10.2.0) | **[HOSTING SELECTION OPEN — Stage 4.]** Any option (Cloudflare Workers/OpenNext, Vercel as today, a container, other) must support server-side rendering and the website's sign-in/session handling. No option is chosen here. |
| Admin dashboard | PDP: Cloudflare static hosting from GitHub. The admin app is a single-page app (static build), so static hosting suits it; privileged operations remain protected by backend authorisation. Optional extra layer: **Cloudflare Access** in front of the dashboard (PDP: "consider Cloudflare Access as a second gate") | [PLANNING BASELINE — Cloudflare Access is an **option requiring validation** (cost, who may sign in, interaction with the app's own sign-in and OTP); Pages vs Workers static assets to compare] |
| Customer mobile app | Expo EAS, Android-first in the initial release plan | [PLANNING BASELINE — validate build/release needs] |
| Supervisor surface | Mobile-friendly web page in a phone browser; no app-store app at launch | [CONFIRMED business decision D12; supersedes any implication of a supervisor app] |
| Professional app/login | Not part of launch: professionals have no login and are recorded by supervisors | [CONFIRMED D20d-1; supersedes PDP's generic reference to a professional app] |
| Media | Cloudinary for images/portfolio and project media; private customer/site media must remain access-controlled | Existing integration; plan details to validate |
| Email | PDP proposes Resend; the existing backend uses **Brevo** | **Provider decision open between Brevo and Resend — PENDING Stage 4.** Do not silently replace Brevo. |
| SMS | PDP mentions MSG91 for SMS OTP "where needed" | **Not approved.** D19 excludes SMS for customer notifications; whether SMS may be used for login OTP is a **separate unresolved decision** (FR-COM-07, 12.2). DLT registration depends on that decision |
| Payments | No payment gateway; customers pay outside the software and payment proof is recorded in the system | [CONFIRMED, D5] |
| CI/CD | GitHub Actions | [PLANNING BASELINE — validate repository and deployment workflow at Stage 4] |
| Monitoring | Sentry and Google Cloud Logging | [PLANNING BASELINE — validate data retention, alerts and costs at Stage 4] |

**Important scope reconciliation:** PDP's heading lists a Customer app and Professional app. The later business decision is that professionals have no login at launch and supervisors use a mobile-friendly web surface. Therefore, the Professional app is not an approved launch deliverable. Only the customer app and supervisor mobile web surface are currently in scope, subject to the broader product release decision.

#### 10.2.2 Database deployment and separation plan

- **Staging:** a separate Neon PostgreSQL project/database, with the PDP proposing the Neon Free plan, for development, automated tests, manual QA and acceptance testing.
- **Production:** a separate Neon PostgreSQL project/database, with the PDP proposing the Neon Launch plan, for genuine customer and business records.
- **Region:** Singapore is the PDP's initial proposal: Neon lists no India region, so the backend is proposed for Cloud Run Singapore to sit beside the database. This is a proposal to validate, not a final regional/data-location decision. See 10.2.4 for the Mumbai alternative.
- **Credentials:** staging and production must have separate database credentials, connection strings and secret configuration. Staging credentials must not be capable of connecting to production.
- **Data separation:** no automatic copying of mock data to production. Production data must not be copied into staging for routine testing. Any sanitised test fixture must be separately created and must not contain real customer data.
- **Schema changes:** Flyway is the migration mechanism identified in the PDP. The same reviewed migration sequence must be validated against staging before being applied to production. No new migration may be created before the V21 dependency (10.4) is resolved.
- **Connection management:** PDP proposes a small connection pool and `minimumIdle=0` to support Neon suspension on low usage. Exact pool settings are Stage 4 implementation decisions and must be validated against workload and connection limits.
- **Production bootstrap:** governed by FR-MIG-04 (Section 9).

#### 10.2.3 Security, backup, reliability and operations

**A. Protections that already exist in the backend** (found in the code and recent security commits; effectiveness in a deployed environment not re-tested here):
- Short-lived JWT access tokens plus **opaque refresh tokens stored only as a digest, revocable and rotated on every use**.
- **Rate limiting backed by the database** (a shared counter store, so it is not tied to one server instance), a client-IP resolver, and rate limits on authentication and media upload endpoints.
- Atomic OTP attempt counting, BCrypt password hashing, single-use password-reset tokens, role checks (`@PreAuthorize`) with row-level checks in services, a single error format that avoids account enumeration.
- Image-URL and upload hardening, booking locking, quotation integrity checks, and an admin audit log (admin actions only).

**B. Controls proposed by the PDP (not yet in place):**
- Backend secrets in **Google Secret Manager**, nothing secret in source control, web bundles or mobile bundles (today: secrets are environment variables set in Render).
- Nightly PostgreSQL backups (`pg_dump`) to a separate private storage location, **30-day retention proposed**, **monthly restore test**; backup destination, owner and runbook undefined.
- **Sentry** error reporting and **Google Cloud Logging** with actionable alerts.
- Cost alerts at 50%, 80% and 100% of budget plus the Cloud Run instance cap; budget alerts do not stop spending.
- Restore and staging-deployment test before production release.
- Cloudflare Access as an optional second gate for the admin dashboard (10.2.1).
- Privacy controls: see 5.18.

**C. Proposed improvements to review at Stage 4 (not requirements):** extending rate-limit and audit coverage to the new modules (payments, change orders, approvals); revisiting the OTP controls if the login-OTP channel changes (FR-COM-07).

#### 10.2.4 Region alternative recorded in PDP

PDP records an alternative for a stronger India-region/latency preference: **Cloud Run in Mumbai with Supabase Pro in Mumbai used as managed PostgreSQL**. Because Neon lists no India region, choosing Mumbai is **not only a change of Cloud Run region — it means replacing Neon with a different database provider (Supabase)**, with its own migration, connection, backup and cost implications, and a data move if done after launch. The PDP's estimate is approximately ₹2,700/month for the database alone including its stated GST allowance (about $25/month Pro with one Micro compute instance and 7 days of daily backups, per the PDP). Singapore is the initial proposal; Mumbai/Supabase is the alternative; **neither is approved**.

Before choosing between Singapore and Mumbai, PDP recommends testing a small API/database query from Indian mobile networks and comparing latency, availability, data-location needs, reliability and total cost. The final region/provider decision is deferred to Stage 4 and should be made before genuine customer data is stored.

#### 10.2.5 Indicative deployment sequence from PDP

| Timing in PDP | Planned work | Exit evidence |
|---|---|---|
| Week 1 | Provider accounts, domain, any required organisation-account details, DLT only if SMS is later approved, and staging setup | Staging API reachable |
| Week 2 | Docker image, Flyway process, CI/CD, secrets and media uploads | Repeatable staging deployment |
| Week 3 | Backups, monitoring, rate limits and web deployment | Successful restore test and monitored staging |
| Weeks 4–5 | Android builds and Play testing | Release checks completed; current Play requirements revalidated |
| Week 6 | Production release and cost review | Production checks and budget alerts live |

This is an indicative sequence, not a committed delivery date. Provider approval, organisation verification and app-store requirements can change the schedule. DLT registration is not part of the currently approved no-SMS scope; it should be considered only if SMS is later approved.

#### 10.2.6 Cost estimates from PDP (planning estimates, not provider quotes)

**Original PDP figures (unchanged, from the PDP monthly cost table; ₹ per month; the PDP states these are planning estimates, not provider quotes, that usage figures are planning assumptions, with an 18% GST allowance and ₹92.2/USD as of 14 December 2026):**

| PDP cost line | Pilot | Growth | Scale | Relevance to current decisions |
|---|---:|---:|---:|---|
| Cloud Run (API) | 0 | 885 | 3,688 | Hosting not approved (10.2.1) |
| Neon PostgreSQL | 673 | 2,028 | 4,426 | Provider not final (Mumbai alternative uses Supabase) |
| Cloudflare hosting (2 sites) | 0 | 0 | 0 | **Based on the invalid static-hosting assumption for the customer website** |
| Cloudinary media | 0 | 0 | 9,128 | Existing integration |
| Expo EAS builds | 0 | 0 | 1,752 | Customer app scope pending (12.2) |
| GitHub Actions | 0 | 0 | 0 | |
| Sentry + Cloud Logging | 0 | 0 | 2,397 | Proposed |
| Email (Resend) | 0 | 0 | 1,844 | **Assumes Resend; Brevo vs Resend is open** |
| **SMS OTP (MSG91)** | **125** | **750** | **3,000** | **SMS-related. Not approved; login-OTP SMS is an open decision (FR-COM-07)** |
| Independent backups (allowance) | 0 | 50 | 200 | Proposed |
| GST allowance (18%) | 144 | 668 | 4,758 | **Includes GST on the SMS line** |
| **PDP total per month** | **942** | **4,382** | **31,193** | **Includes the SMS and Resend lines above** |

PDP usage assumptions behind these figures: Pilot 200k API requests/month, 100k billed backend seconds, Neon 0.25 CU for 8 hours/day, 2 GB storage, 500 SMS OTPs; Growth 1M requests, 400k seconds, Neon 0.25 CU always on, 5 GB, 3,000 SMS OTPs; Scale 3M requests, 1.2M seconds, about 0.5 CU average, 20 GB, 15,000 SMS OTPs.

| Scenario | PDP monthly estimate (as published) | PDP notes |
|---|---:|---|
| Pilot run-rate | About ₹942/month (PDP summary rounds to ₹900) | Low usage; Neon compute asleep outside the assumed usage window; free tiers where available |
| Initial launch budget | ₹2,000–₹3,000/month | Pilot run-rate plus allowance for one warm backend instance if cold starts hurt (PDP: about ₹1,200–₹1,700/month before GST) |
| Growth | About ₹4,382/month (rounded to ₹4,400) | Higher usage, selected free tiers retained |
| Scale | About ₹31,193/month (rounded to ₹31,200) | Free tiers end; Cloudinary is the largest driver |

**How to read these figures.** (1) They are the PDP's planning estimates, **not provider quotations**. (2) Every total includes SMS OTP costs (and the Scale total includes Resend email), although SMS is not approved and the email provider is undecided; so the totals **must not be treated as the cost of the approved scope**. (3) This document does **not** publish adjusted totals; any re-estimate without the SMS lines, with Brevo, or with a different region/database must be prepared and labelled as a new planning estimate at Stage 4. (4) Neon Launch has **no uptime SLA** (PDP §3); that is a risk for a production database holding customer and payment records.

PDP also lists indicative one-time/annual items: Google Play registration about ₹2,300 once; domain about ₹1,000–₹1,500 yearly; Apple Developer Program about ₹9,100 yearly only if iOS is added; and DLT registration about ₹5,900 only if SMS is adopted. Payment gateway fees are excluded because no gateway is approved. Business email, paid support and staff time are also excluded. All amounts must be rechecked against provider pricing and actual usage before approval or purchase.

#### 10.2.7 Scheduled jobs, scale-to-zero and multiple instances (risk recorded, not resolved)

**Existing scheduled jobs (four, found in the backend code):**

| Job | Schedule | Purpose |
|---|---|---|
| Urgent SLA sweep (`UrgentSlaScheduler`) | Every 1 minute (configurable) | Alerts on urgent items |
| Cloudinary cleanup sweep (`CloudinaryCleanupScheduler`) | Every 1 minute (configurable) | Cleans up media |
| OTP cleanup (`OtpCleanupScheduler`) | Every hour | Removes expired OTP records |
| Rate-limit counter cleanup (in `RateLimiterService`) | Every 10 minutes | Removes expired counters |

No job-locking mechanism (such as a distributed lock) was found, and the backend keeps an in-memory (Caffeine) cache per instance.

**Risks if the PDP's Cloud Run plan is adopted** [TECHNICAL RISK — Stage 4]:
1. **Scale to zero:** with request-based billing the instance can be stopped when idle. Jobs that run "every minute" would then **not run** while there is no traffic, so SLA alerts and cleanups could be delayed or skipped.
2. **Multiple instances:** with a cap of up to 3 instances, each instance would run every job, so the same sweep could run **up to three times at once** (duplicate alerts or cleanup work) unless the jobs are made safe to run concurrently or moved to a single scheduler.
3. **Per-instance cache:** cached data can differ between instances.
4. **Keeping one instance warm** (PDP: about ₹1,200–₹1,700/month before GST) would reduce risk 1 but changes the cost estimate.
5. **Today:** a "keep-backend-warm" GitHub workflow exists, which suggests the current Render free plan also sleeps when idle; whether the jobs run reliably today was not tested.

Which approach to use (always-on instance, external trigger, single scheduler instance, or another option) is a Stage 4 decision. No option is chosen here.

#### 10.2.8 Scaling considerations (planning view; no capacity is claimed)

- The business target is 50–100 simultaneous projects (WD). **This document does not claim the current or proposed system supports it**; Stage 4 must test it with evidence.
- PDP growth/scale assumptions: 1M and 3M API requests/month, Neon 0.25 CU always-on and about 0.5 CU average, storage 5 GB and 20 GB (10.2.6).
- PDP position: start with one Spring Boot modular monolith serving all clients; "not yet needed": Kubernetes, microservices, a dedicated Redis server, or a separate backend per client — add them only if measurements justify it. This document adopts no additional infrastructure.
- Limits found in earlier discovery that bear on scale (to be confirmed at Stage 4): small database connection pool, per-instance cache, missing indexes on frequently filtered columns, unbounded growth of notification and audit tables, and the scheduled-job issues in 10.2.7.
- Moving to a permission-based staff model and adding projects, tasks, reports, payments and media (Sections 5.4–5.17) will increase data volume and query load compared with today's booking-only model.

### 10.3 Items that must be reconciled or validated before deployment

1. **Current Neon inventory:** verify the actual Neon projects, databases, branches and connection targets. The business has said existing bookings and quotations are mock/test data, but no database may be deleted or reset until the actual environment and contents are confirmed.
2. **Neon plan and region:** verify that the proposed Free staging and Launch production plans, Singapore region, compute behaviour, backup capabilities and pricing are still available and suitable.
3. **Singapore (Cloud Run + Neon) vs Mumbai (Cloud Run + Supabase):** decide based on measured latency from Indian networks, data-location requirements, availability and total cost. Mumbai means **changing the database provider**, not just the region (10.2.4). No choice is final in this document; decide before real customer data is stored.
4. **Hosting selection:** (a) the **customer website** is a server-side Next.js application, so its host must support server-side rendering and its own database access — selection open; (b) the **admin dashboard** is a static single-page app — compare Cloudflare Pages vs Workers static assets, and whether to add Cloudflare Access.
5. **Email provider:** decide whether to retain the existing Brevo integration or adopt the PDP's proposed Resend. This is not decided by the deployment plan alone.
6. **SMS conflict:** D19 excludes SMS and WhatsApp for customer notifications; **SMS for login OTP is a separate unresolved decision** (FR-COM-07). MSG91 and DLT registration stay out of scope until the business decides.
7. **Professional app conflict:** PDP generically lists a Professional app, but D20d-1 confirms no professional login at launch. The professional app must not be treated as an approved launch item.
8. **App-store route:** recheck current Google Play organisation/personal account requirements, any D-U-N-S requirement and testing period before account registration or scheduling.
9. **Pricing:** recheck all provider prices, exchange rates, GST treatment and free-tier limits at procurement time; figures above are not quotes.

### 10.4 Existing technical dependency — V21 (single canonical statement)

A database-structure change step numbered **V21** is recorded as applied in the current Neon database but is **absent from the code repository**. A clean database build (as needed for staging and production) and Flyway validation may therefore differ from the current database. **This is a blocker:** it must be investigated and reconciled before any new migration or production schema deployment. [TECHNICAL BLOCKER — recorded only; not repaired in Stage 3]

---

## 11. Assumptions (not yet confirmed)

| # | Assumption | Where used |
|---|---|---|
| A1 | Supervisors see only projects they are assigned to. | FR-ACC-03 |
| A2 | Customer-facing stage wording is as proposed in 4.2. | 4.2 |
| A3 | Quotation revisions keep history; quotation PDF is produced. | FR-QUO-08, 09 |
| A4 | A site visit needs an inspection report to be completed. | AC-SV-2 |
| A5 | Change orders outside limits also need Director approval. | FR-CO-05 |
| A6 | Customers do not see internal costing/margins or Director escalations. | Section 6 |
| A7 | A payment awaiting verification is not counted as paid. | AC-PAY-1 |
| A8 | Audit records are kept for the listed actions. | FR-AUD-01 |
| A9 | "Pending Payments" = unpaid, verified-due amounts. | 5.13 |
| A10 | Quotations are normally preceded by a site visit. | FR-WF-08 |
| A11 | Customer notification events listed in FR-COM-01. | 5.14 |
| A12 | Videos can be attached to daily reports and stay internal unless Admin publishes them. | FR-RPT-07 |
| A13 | Customer sees customer-inspection date/time/status; cleanliness/safety notes are internal. | FR-QI-10, Section 6 |
| A14 | Design and specification versions keep history; drawings are internal until a visibility decision. | FR-DES-05/06 |
| A15 | A high quotation total alone is **not** assumed to require Director approval; this is unconfirmed, not decided. | FR-QUO-05 |

### 11.1 Existing behaviour awaiting confirmation for the new operating model
FR-CUS-03 (customers submit their own enquiries), FR-QUO-07 (customer accepts/rejects quotation) and FR-SHW-02 (showcase items are not purchasable) describe how today's software behaves. They are carried forward for review, not decided.

---

## 12. Unresolved items

### 12.1 Values to be supplied (configurable; no values invented)
- Maximum discount percentage — **To be supplied**
- Minimum permitted project margin — **To be supplied**
- Payment verification threshold — **To be supplied**
- Other commercial limits requiring management approval — **Pending business decision**
- Company pricing rules used to verify a quotation (FR-QUO-04) — **To be supplied**

### 12.2 Business decisions pending
- Who may authorise an exception to "no work without approved quotation and advance" (Rule 1).
- Whether any duty other than Admin may record payments (an Accounts & Billing duty), given only "Admin records" is confirmed.
- Whether Admin may ever hold the approval permission (self-approval of exceptions).
- Treatment of a payment exactly equal to the threshold.
- Whether the 20-stage view is derived automatically or set manually (D16 asked to re-confirm at design).
- **Customer mobile application launch scope:** is the customer app part of the first launch, or is the customer website the only customer surface at launch? Throughout this document "web/app" is used because both exist today; the decision changes app-store, release and cost items in Section 10. [PENDING]
- **SMS for login OTP:** may SMS be used for login/verification codes (separate from D19 notifications)? (FR-COM-07) [PENDING]
- **High quotation total:** should a very high total alone require Director approval? (not selected as a trigger; not decided; FR-QUO-05) [PENDING]
- **Design approval:** who approves a design/specification, whether approval is required before execution, whether the customer sees approved designs, and whether the "Interior Design Professional" is a staff account or a worker record (FR-DES-04/06/07). [PENDING]
- **Privacy/legal:** consent wording, account-deletion handling, retention periods and DPDP obligations need legal validation before production launch with real customer data (5.18). [PENDING — legal]

### 12.3 Smaller clarifications
- What counts as "Active" in Active Projects; which quotation states count as Pending Quotations.
- Meaning of an "inactive / unmonitored" project.
- Refund handling.
- Complaint response-time targets.
- Quality checklist content and defect/rework handling.
- How material quality checks, supplier quotations, cleanliness/safety observations and customer inspections are recorded in detail (FR-MAT-04/05, FR-QI-09/10).
- Formulas/targets for Reports & Analytics and WD §12 role KPIs.
- Whether the customer sees that a payment was Director-verified.
- Project ID numbering rules.
- What a customer-communication record must contain.
- Exact production starting configuration (categories, first Director/Admin).
- Exact list of customer notification events.

### 12.4 Technical dependencies and risks (listed, not resolved)
- **Blocker:** missing migration V21 — see 10.4 (the single statement).
- Moving from fixed roles to permission-based staff accounts is a major change needing explicit approval before implementation.
- Existing customer web and app depend on today's booking/quotation shapes; changes affect all clients.
- Seeded demo credentials exist in earlier migrations and documentation and must not reach production (FR-MIG-04).
- Capacity for 50–100 projects is a business goal, **not** claimed as supported today (10.2.8).
- Neon project/database inventory, including whichever database the customer website's own sign-in data uses, before any cleanup or production provisioning (FR-MIG-06).
- Customer website hosting: it is a server-side Next.js app, so "static hosting" does not apply; selection open (10.2.1, 10.3 #4).
- Scheduled jobs under Cloud Run scale-to-zero and multiple instances (10.2.7).
- Singapore (Neon) vs Mumbai (Supabase): a database-provider decision (10.2.4, 10.3 #3).
- Brevo vs Resend (10.2.1, 10.3 #5); SMS decisions (FR-COM-07); Cloudflare Access option (10.2.1).
- The PDP's generic Professional app entry conflicts with D20d-1; only the customer app (scope pending) and the supervisor mobile web surface are candidates.
- PDP cost totals include SMS and Resend lines (10.2.6); provider prices, free-tier limits, Google Play account requirements and D-U-N-S/testing requirements must be revalidated before procurement.
- Legal validation of privacy requirements (5.18).

---

## 13. Traceability

### 13.1 Requirements → sources
| Requirement group | WD source | Decisions |
|---|---|---|
| FR-ACC (access) | §1, §2F, §3, §8, §10, §11 | D1, D11, D5a |
| FR-WF (workflow) | §6, §10 | D16 |
| FR-CUS | §2A, §7 | D19 |
| FR-SV | §2B | D7 |
| FR-QUO | §2C, §4, §10 | D2, D3, D3a |
| FR-PRJ | §2D, §6 | D13, D14 |
| FR-WRK | §3, §4, §8 | D13, D13a, D20d-1, D20d-3 |
| FR-TSK / FR-MAT (incl. FR-MAT-04 supplier quotations, FR-MAT-05 material quality, FR-MAT-06) | §2D, §2E, §3 (item 8) | D8, D14 |
| FR-RPT (incl. FR-RPT-07 videos) | §9, §3 (item 10) | D6, D14, D15 |
| FR-DES (designs, drawings, specifications) | §1, §3, §11 | D2, D10 (version/history is an assumption, A14) |
| FR-PRV (privacy) | — (not in WD) | PDP §5; legal validation pending |
| FR-PAY | §2F, §10 Rule 3 | D5, D5a, D5b |
| FR-CMP | §7 | D17 |
| FR-CO | §3, §4, §10 Rule 2 | D10 |
| FR-QI (incl. FR-QI-09 cleanliness/safety, FR-QI-10 customer inspection) | §2G, §3 (item 14), §10 Rule 5 | D9 |
| FR-SUP | §3 | D12 |
| FR-DSH | §7, §12 | D11, D14, D15 |
| FR-COM | §5 | D18, D19 |
| FR-SHW | — (not in WD) | D20d-2 |
| FR-AUD | §10 | assumption A8 |
| FR-MIG / FR-ENV | — (not in WD) | D20a, D20b |
| Deployment plan reference (Section 10.2) | Production Deployment Plan v2, §§1–7 | D12, D19, D20b, D20d-1; all hosting/provider/cost items remain planning baseline for Stage 4 validation |

### 13.2 WD section coverage
| WD section | Covered in |
|---|---|
| §1 Company working structure | 3 |
| §2A–§2G Admin responsibilities | 5.1, 5.2, 5.3, 5.4, 5.6, 5.8, 5.11 |
| §1 / §11 Design & Technical, Interior Design Professional | 5.17 (added in this revision) |
| §3 Professional / execution department | 3, 5.5, 5.7 (videos), 5.6 (material quality), 5.11 (cleanliness/safety), 5.12 |
| §4 Admin–Supervisor coordination | 3.4 |
| §5 Customer communication | 5.14, 3.3 |
| §6 Workflow (20 stages) | 4 |
| §7 Software modules and 5 KPIs | 5, 5.13 (Customer, Site Visit, Quotation, Project, Supervisor, Task, Material, Progress, Payment, Quality, Complaints, Reports) |
| §8 Reporting structure | 3.4 |
| §9 Daily reporting | 5.7 |
| §10 Five rules | 7.1, 4.3 |
| §11 Recommended positions | 3.2 |
| §12 Performance indicators | 5.13 (formulas pending) |
| Final advice / SOP | 1.3 (SOP out of scope) |

### 13.3 Deployment plan source coverage

**Decision numbering note:** the decisions register (Section 2) uses the numbers from the discovery decision log, which is kept outside the repository (`~/.claude/plans/magical-brewing-sundae.md` and `nested-herding-feigenbaum.md`). D4 does not exist in that log. Section 2 restates every decision so that this document stands alone. Requirements added in the latest revision (existing-infrastructure inventory, design, privacy, videos, supplier quotations, material quality, cleanliness/safety, customer inspection) are traced to WD and PDP sections in 13.1 and 13.2.

Section 10.2 records the separate staging/production database plan and the previously discussed deployment outline from **GRIHVASU Production Deployment Plan, Version 2 (15 December 2026)**. These details are not attributed to Work Distribution because they come from the deployment plan, not WD. Provider, region, pricing, hosting and rollout choices remain subject to Stage 4 validation.

### 13.4 Items in WD not carried into requirements
- Written SOP documents (10 listed): out of scope for this document.
- Material consumption and wastage (WD §2E): deliberately deferred (D8).
- Quality/rework performance measurement: deferred (D15).
- Position "Software Development Team" (WD §11): not a business-operations function; not modelled.
