# Audit Workspace · evaluation guide

This version supports an internal NAO audit team and an external organisation through a shared assignment record. The English and French interfaces offer the same register, assignment files and workflows. All names, sample statements, evidence and findings in the trial are fictional.

## Source documents checked on 14 December 2026

The [NAO notice page](https://nao.govmu.org/nao/) links to the [17-page EOI issued on 30 November](https://nao.govmu.org/nao/wp-content/uploads/2026/11/AUD-EOI-1-2026-2027-Expressions-of-Interest-for-Dashboard.pdf). The published file matched the supplied PDF byte for byte. Its third section contains the response forms. The [official press notice](https://gisnews.govmu.org/GalleryFile/GetCommuniqueDocument?communiquesFileName=Press+Notice-Expressions+of+Interest-National+Audit+Office.pdf&newsId=3141) covers submission arrangements and points to the same technical document. No entry for this reference was found in the [public addenda register](https://publicprocurement.govmu.org/publicprocurement/?page_id=775) on the review date. Later notices can change the scope.

The [NAO site palette](https://nao.govmu.org/nao/wp-content/uploads/elementor/css/post-6.css) provided the deep blue and warm accent for the trial. The application has its own visual identity.

## Live walkthrough

Open the application using the [trial launch guide](../codespace/README.md). An on-site demonstration can run on the host machine. An online demonstration can use a private Codespace with access arranged for the presenters. Use separate browser profiles for different participants. The trial also includes populated assignments at different stages for a shorter presentation.

| EOI coverage | What the evaluator can do | Result to inspect |
| --- | --- | --- |
| §2.1–2.2 and §7.3, statements | Sign in as `auditee` and submit a fictional statement for Laguna Water Authority. Registry can also record an incoming document. | One receipt, the original file and a mission reference. The active approved portfolio supplies the division and head at receipt. |
| §1.2 and §7.3, team allocation | As `division-head`, open the received file, select the team leader and auditors and save. | Assigned users gain access. The history records the action, time and actor. |
| §1.3 and §2.2, approvals | As `team-leader`, save and submit the plan. As `committee`, return it with a reason or approve it. | Approval opens fieldwork. A returned plan can be amended and resubmitted. A submitter cannot approve their own submission. |
| §1.4 and §7.3, online requests | As `auditor`, open two requests. As `auditee`, attach evidence to an open request and then answer it. | Each answer and its supporting files remain linked to the specific request and assignment. Outstanding requests remain visible. |
| §2.2 and §7.3, progress and reports | Open the register, search an organisation or reference, filter by stage and export the selection. | The register, CSV and assignment detail use server-authorised records. The timeline records actual operations. |
| §1.4 and §7.3, outputs | Complete fieldwork after the requests are answered. Create a Management Letter, upload a replacement version and an Audit Report, then issue the documents. | The superseded letter remains traceable internally. A ministry can have a Reference Sheet. The approved portfolio specifies whether one is required. |
| §1.5, Registry | As `registry`, file the completed record and close the assignment. | The assignment obtains a filing reference. The file includes versions, evidence, decisions and timestamps. The closed assignment has no further workflow actions. |
| §3.1 and §7.3, user management and access control | As `admin`, inspect the directory, suspend a trial user and try another API action from that user's open session. Reactivate the user. | The next request after suspension is denied. The administrative change is recorded. Administrative profiles are protected against suspension from this screen. |

## Workflow and security decisions for the trial

The division head assigns the team. A team leader or division head submits the plan. A committee member decides. Returning a plan requires an explanation. The trial blocks completion of fieldwork while an information request is open. These are working assumptions for evaluation. The NAO must validate its portfolio, delegation, exception and approval rules. The conceptual [BPMN workflows](workflows.bpmn) describe these decisions and the associated data flow.

The branded Keycloak page and audit workspace share one origin. Spring exchanges the authorisation code with PKCE and maintains the server-side session. Identity operators enrol named users and reserve the privileged ADMIN role in the realm. Internal application administrators can assign business roles, division or organisation to a verified identity in User access. The next API request checks the stored grant and suspension status. If the signed institutional scope changes at a later login, the application discards the previous local grant. Keycloak sign-out and thirty minutes of application session inactivity end access through their respective flows.

Access to Registry staff, committee members and administrators spans the trial portfolio. A division head works on their assigned portfolio. Team members receive named assignments. An auditee sees its own organisation's statements, requests, responses, externally supplied evidence and issued documents. Internal workpapers, draft letters, plans and staff history remain internal. Confirm the allowed scope for committee members, administrators and released documents before operational use.

## Documents, infrastructure and operation

- Uploads accept PDF, TXT, CSV, DOCX, XLSX, PNG and JPEG up to **10 MiB** per file. The multipart request limit is **11 MiB**. The operational installation requires ClamAV to return a clean verdict before storage. A detection, timeout or scanner outage rejects the upload. The training configuration can run without scanning. Site-specific electronic signatures and records retention rules require confirmation from the NAO.
- PostgreSQL holds file bytes, metadata, assignment history and filing references. Identity and audit data use separate databases and credentials. Each document or decision commits together with its history. The operational tools back up both databases with authenticated encryption and rehearse restoration to isolated volumes. Operators also protect the confidential site configuration, keys and certificates. [Deployment and recovery](../deployment/README.md)
- A supported current browser on a desktop, tablet or phone is the client prerequisite. The browser needs a live connection for reading, updates and uploads. The trial provides no disconnected editing or synchronisation. A CSV or an explicitly downloaded document can be viewed offline under the organisation's device and handling rules.
- The [launch guide](../codespace/README.md) gives the trial environment and resource allocation. Production sizing depends on simultaneous users, upload frequency, average file size, retention and backup policy. At 10 Mbit/s upstream, a 10 MiB upload takes about 8.4 seconds before overhead. This is a planning example. A contractual minimum bandwidth or concurrency target requires measurements on the NAO network.
- The same application image can run on a GOC-hosted Linux VM or on private cloud infrastructure. A hybrid arrangement could keep files and the identity provider at the GOC with the application on a private link. Review identity endpoints, encryption, network latency and data residency for that topology. The supplied configuration runs a single application instance. Scaling to multiple instances requires shared sessions or session affinity, a suitably sized database and a tested failover plan.
- Internal administrators manage each organisation’s routing, ministry reference-sheet requirement and optional independent document review in Directory. Settings publishes versioned text or choice fields for statement receipt. Each assignment retains its original routing, document rules and answers. Register users can choose which optional columns appear on their device. New process types require a release.
- The user guide, portfolio guide and operator procedures support training and handover. The proposed engagement language is English for written material and French for meetings, live demonstrations, oral training and oral support, subject to NAO agreement. Support hours, escalation contacts, maintenance windows, service levels and site acceptance criteria require agreement. [User guide](user-guide.md)

## Repeatable validation

The container build runs the Maven tests and the Angular production build. After a local launch, `python3 -B codespace/smoke.py` checks sign-in, session claims and sign-out with seven independent browser sessions. Run `python3 -B codespace/check-workflow.py` to exercise the real identity provider, gateway, application and database together. Each successful workflow check leaves one clearly labelled, closed trial assignment. The automated scripts use the localhost origin. A private GitHub Codespace uses its own HTTPS origin.

The frontend build currently emits an upstream deprecation notice for the transitive development dependency `dts-resolver`. The Java build reports use of a deprecated JDK internal method by the Lombok annotation processor. Track those upstream changes when updating the locked frontend toolchain and Spring-managed dependencies.

## Procurement evidence

The working demonstration addresses the technical demonstration in §7 of the Terms of Reference. Supplier experience, installation history, reference sites, testimonials, team qualifications, staffing availability and the signed response forms are separate evaluation items. This guide makes no claim of supplier qualification, acceptance, production accreditation or deployment at the NAO.
