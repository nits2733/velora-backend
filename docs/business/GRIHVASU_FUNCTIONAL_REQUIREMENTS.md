# Grihvasu — Functional Requirements Document (Stage 3)

**Status:** DRAFT for business review. Stage 3 of 6 (Requirement Finalisation). No design, architecture or implementation is included or implied.
**Primary source:** `Work Distribution..docx` (referred to as **WD** with its section numbers).
**Decision source:** discovery decision log (referred to as **D#**; see Section 13).
**Rule of this document:** every requirement is marked **[CONFIRMED]** (stated in WD and/or confirmed by the business owner), **[ASSUMPTION]** (reasonable reading, not yet confirmed) or **[PENDING]** (needs a business decision or a value). Nothing marked [ASSUMPTION] or [PENDING] is approved.

---

## 1. Purpose, scope and sources

### 1.1 Purpose
Define, in business terms, what the Grihvasu software must do so that Grihvasu can operate as a project-management-driven interior company in which the Director does not personally manage every project (WD §Final Advice; target 50–100 simultaneous projects).

### 1.2 In scope
Customer enquiry to project closure for interior and home-service work: customers, site visits, quotations, projects, workforce allocation, materials, daily reporting, payments, quality inspection, complaints, change orders, closure, customer communication, dashboards and the permissions that govern them.

### 1.3 Out of scope (this document)
- Target architecture, data model, APIs, screens, migrations, implementation plan (Stages 4–6).
- Payment gateway, WhatsApp, SMS (D5, D19).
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
| D3 / D3a | **Director approval is required only for exceptions:** discount above a limit, margin below a limit, special terms or credit. A high total alone does not trigger approval. **Limit values are pending.** | 5.3, 7, 12 |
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
- **FR-CUS-03** Customers can also submit an enquiry themselves in the web/app. [CONFIRMED — exists today; retained]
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
- **FR-QUO-05** Exceptions require **Director approval** before the quotation can be sent: (a) discount above the limit; (b) margin below the minimum; (c) special commercial terms or credit. A high total alone does not require approval. [CONFIRMED, D3a]
- **FR-QUO-06** Limits are **configurable values**: maximum discount %, minimum margin, and any other commercial limit. **To be supplied.** No default is assumed. [PENDING]
- **FR-QUO-07** A quotation has line items. Customer can accept or reject. [CONFIRMED — exists today]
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

AC-MAT-1: For any project Admin can see each required material, its supplier, quoted/paid amount and delivery status.
AC-MAT-2: The system provides no stock-balance or inventory screen.

### 5.7 Daily reporting and progress (WD §9; D6)
- **FR-RPT-01** Every active project shall have a daily progress report submitted by its Supervisor. [CONFIRMED, WD §9]
- **FR-RPT-02** Report fields: Project ID, Customer name, Site location, Supervisor, Today's work, Work completed (percentage/quantity), Pending work, Material required, Issues faced, Photographs (before/after), Next-day plan. [CONFIRMED, WD §9]
- **FR-RPT-03** Admin reviews each report and updates the project dashboard; if a report is missing Admin follows up. [CONFIRMED, WD §9]
- **FR-RPT-04** The full report is **internal**. [CONFIRMED, D6]
- **FR-RPT-05** Admin writes/approves a short **customer update** with photos from the report; only this reaches the customer. [CONFIRMED, D6]
- **FR-RPT-06** A missed daily report is tracked (for the filed-% KPI and Admin follow-up) but is **not** a delay trigger. [CONFIRMED, D14, D15]

AC-RPT-1: The customer never sees any field of the internal report unless Admin has published it as a customer update.
AC-RPT-2: Admin can list active projects with no report for today.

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

AC-QI-1: Closure is refused until an inspection exists, Admin has verified it, and customer confirmation (or Admin-recorded confirmation) exists.
AC-QI-2: Closure does not require a Director action.
AC-QI-3: After closure, project photographs and records remain viewable by authorised staff.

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

AC-COM-1: Every customer-visible message shows a team label and, internally, a named sender can be looked up.
AC-COM-2: No message is sent through WhatsApp or SMS.

### 5.15 Design showcase (D20d-2)
- **FR-SHW-01** Admin uploads and publishes showcase designs on behalf of Grihvasu. Customers see company work, not individual professionals' profiles. [CONFIRMED]
- **FR-SHW-02** Showcase items are never directly purchasable; prices come only from a quotation. [CONFIRMED — existing business rule retained]

AC-SHW-1: A showcase item can be published only by a staff member with the showcase permission.

### 5.16 Audit and accountability (WD §10; Section 8 of discovery)
- **FR-AUD-01** The following shall leave a record of who and when: quotation send/approve; Director exception approval; payment record and verification; payment-term or credit change; change-order approval; assignment of supervisors; project closure; threshold/limit changes. [ASSUMPTION — required to make the "no payment without documentation" and approval rules provable; scope to confirm]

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
- **FR-MIG-06** The statement that today's single database is entirely mock data is **to be verified by the business owner**. [PENDING]

---

## 10. Environments

- **FR-ENV-01** Two **separate** databases: **Staging** (development, testing, validation) and **Production** (real data). They are **planned and not yet provisioned**. [CONFIRMED, D20b]
- **FR-ENV-02** Production data is never used for development or testing. [CONFIRMED]
- **FR-ENV-03** Staging and production use **separate credentials**. [CONFIRMED]
- **FR-ENV-04** Mock data is never automatically copied into production. [CONFIRMED]
- **FR-ENV-05** Structure changes must run cleanly on both environments. [CONFIRMED]
- **FR-ENV-06** Staging must be unable to connect to the production database. [CONFIRMED intent; mechanism is Stage 4]

**Technical dependency / risk (recorded, not resolved here):** a database-structure change step numbered **V21** is recorded as applied in the current database but is **absent from the code repository**. A clean build of production from nothing would therefore not match the current database. This must be resolved **before any new structure change is made**. [RISK — to be handled after approval, not in Stage 3]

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

### 12.3 Smaller clarifications
- What counts as "Active" in Active Projects; which quotation states count as Pending Quotations.
- Meaning of an "inactive / unmonitored" project.
- Refund handling.
- Complaint response-time targets.
- Quality checklist content and defect/rework handling.
- Formulas/targets for Reports & Analytics and WD §12 role KPIs.
- Whether the customer sees that a payment was Director-verified.
- Project ID numbering rules.
- What a customer-communication record must contain.
- Exact production starting configuration (categories, first Director/Admin).
- Exact list of customer notification events.

### 12.4 Technical dependencies and risks (listed, not resolved)
- Missing migration **V21** (Section 10).
- Moving from fixed roles to permission-based staff accounts is a major change needing explicit approval before implementation.
- Existing customer web and app depend on today's booking/quotation shapes; changes affect all clients.
- Seeded demo credentials exist in earlier migrations and documentation and must not reach production.
- Capacity for 50–100 projects is a business goal, **not** claimed as supported today.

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
| FR-TSK / FR-MAT | §2D, §2E, §3 | D8, D14 |
| FR-RPT | §9 | D6, D14, D15 |
| FR-PAY | §2F, §10 Rule 3 | D5, D5a, D5b |
| FR-CMP | §7 | D17 |
| FR-CO | §3, §4, §10 Rule 2 | D10 |
| FR-QI | §2G, §10 Rule 5 | D9 |
| FR-SUP | §3 | D12 |
| FR-DSH | §7, §12 | D11, D14, D15 |
| FR-COM | §5 | D18, D19 |
| FR-SHW | — (not in WD) | D20d-2 |
| FR-AUD | §10 | assumption A8 |
| FR-MIG / FR-ENV | — (not in WD) | D20a, D20b |

### 13.2 WD section coverage
| WD section | Covered in |
|---|---|
| §1 Company working structure | 3 |
| §2A–§2G Admin responsibilities | 5.1, 5.2, 5.3, 5.4, 5.6, 5.8, 5.11 |
| §3 Professional / execution department | 3, 5.5, 5.12 |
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

### 13.3 Items in WD not carried into requirements
- Written SOP documents (10 listed): out of scope for this document.
- Material consumption and wastage (WD §2E): deliberately deferred (D8).
- Quality/rework performance measurement: deferred (D15).
- Position "Software Development Team" (WD §11): not a business-operations function; not modelled.
