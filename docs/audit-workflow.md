# Audit assignment workflow

The workspace follows an assignment from receipt of financial statements to Registry filing and closure. All names, organisations, correspondence and attachments in the demo are fictional.

## Operational roles

| Step | Who can act | What the application records |
| --- | --- | --- |
| Submit financial statements | Auditee for its own organisation, or Registry | The original file, reporting period, receipt event and reference. The approved portfolio supplies the responsible division and divisional head. |
| Assign the team | Recorded divisional head | One team leader and at least one auditor with active profiles in that division. Reassignment remains available during planning. |
| Prepare the plan | Assigned team or divisional head | Each saved plan and its author. The team leader or divisional head submits it to the Monitoring Committee. |
| Review the plan | Monitoring Committee | Approval opens fieldwork. A return requires a reason and reopens planning. The submitter cannot approve the same submission. |
| Collect information | Assigned team and the auditee | Each question has its own answer and supporting documents. The auditee uploads evidence before confirming its answer. Internal workpapers stay internal even if linked to a question. |
| Complete fieldwork | Assigned team leader or divisional head | The reporting stage opens when all information requests have answers. |
| Prepare and issue deliverables | Assigned team or divisional head prepares, team leader or divisional head issues | A management letter can be written in the application or uploaded. An uploaded replacement preserves the superseded draft. Issued files are immutable. |
| File and close | Registry | Filing seals the assignment and its document versions under a unique Registry reference. Closure records a separate dated action. |

The demonstration requires an issued management letter and audit report for filing. The portfolio can require a reference sheet for a ministry. That decision is copied onto the assignment at receipt. A ministry can also receive a reference sheet voluntarily. Any deliverable already opened must be issued or superseded before filing.

## Visibility and storage

The receipt form sends an `Idempotency-Key` for each submission. Retrying with the same user, organisation, key and file returns the original assignment. A changed file or period under that key is rejected. A separate submission for the same reporting period remains possible.

The list, count, assignment details, download and mutation endpoints all enforce the authenticated user's scope. Registry, Committee and administrators have internal reading access. Divisional heads read their assigned portfolios. Auditors and team leaders read their own assignments. An auditee sees the status, statements, requests, its own supporting evidence and issued documents for its organisation. Plans, history and internal working papers stay within the NAO. Administrative access alone cannot approve a plan or issue a report.

Uploads accept PDF, DOCX, XLSX, TXT, CSV, PNG and JPEG filenames, up to 10 MiB per file. The operational installation scans the received bytes through its private ClamAV service. A detection rejects the upload. If scanning is unavailable, the transaction rolls back and the previous document version remains current. The training installation can run without a scanner. Authorised downloads return the original bytes held in PostgreSQL. Each document, stage transition and corresponding audit event share a transaction. A row lock serialises decisions on a single assignment. History uses database timestamps and retains the authenticated username. Reference numbers use the calendar year in Mauritius.

## Decisions for NAO validation

Internal administrators maintain the organisation portfolio in Directory. They can require independent committee approval of each final document for new assignments. Routing and document rules are fixed at receipt. The division of approval powers, required responses, release authority and policy for Registry filing require NAO validation. Registry filing creates an internal reference for the complete dossier. An external records-management interface, records-retention periods, signature requirements and classification schedules require NAO specifications. The application requires a network connection. [Organisation portfolio and review guide](portfolio-management.md)

The six sample assignments load only under the explicit Liquibase `demo` context on PostgreSQL. Organisational routing, ministry filing rules, document review and additional receipt fields can be configured in the application. Introducing a new type of workflow step requires a versioned application change.
