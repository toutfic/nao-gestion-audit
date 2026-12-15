# Audit Workspace operations

This directory deploys a single-host installation with an empty audit portfolio, an empty NAO identity realm and a separate HTTPS gateway. `codespace/run` starts the fictional training installation. Its databases, passwords, and realm must stay separate from the operational installation.

## Prepare the site

Use an approved Linux Docker host with Compose v2 or later. The same layout can run on a GOC on-premises VM or a controlled cloud VM. Treat the Docker host and its administrators as the trust boundary. The gateway terminates TLS. Connections on the private single-host Docker networks use cleartext. A multi-host or hybrid installation needs its own authenticated, encrypted service links. This layout uses one application process and local sessions. A restart requires users to sign in again.

Choose a dedicated DNS name on port 443, a site TLS certificate with its complete chain, encrypted storage for both PostgreSQL volumes and capacity for recovery. Obtain a release image from the tested source revision or the approved image registry. Build with `docker build --tag nao-audit:<release> .` from the repository root if needed. Pin the deployed application and ClamAV images by digest. Allow outbound updates from the scanner to the authorised signature mirror. The scanner image must run both clamd and freshclam and include initial signatures. Budget at least 4 GiB for the scanner and measure concurrent uploads alongside database and Java workload before setting a site limit. [Official ClamAV container guidance](https://docs.clamav.net/manual/Installing/Docker.html)

Create an operator-owned directory such as `/etc/nao/private`, protected from other host users. Supply the following files from the site vault. The host must allow each service's container UID to read its assigned mounts. File-backed Compose secrets are bind mounts. Use host ACLs for those UIDs or leaf-file modes readable inside an operator-only directory. Keep the private key restricted to the gateway. [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/)

| File | Purpose |
| --- | --- |
| `audit-bootstrap`, `identity-bootstrap` | Two independent PostgreSQL bootstrap credentials |
| `audit-password`, `identity-password` | Separate credentials for the two unprivileged database accounts |
| `oidc-secret` | Confidential client shared by Spring and the identity realm |
| `tls-chain.pem`, `tls.key` | Public certificate chain and corresponding TLS private key |

Generate each database or OIDC credential separately with at least 32 random characters. Store it as one line without a trailing newline. Keep the recovery encryption certificate and private key under separate custody. Include the site configuration, deployment version, secrets and TLS material in the site's encrypted vault backup. These files are outside the database backup.

Create the following non-secret deployment settings in `/etc/nao/site.env`, replacing the values with the site's choices.

```dotenv
NAO_HOST=audit.example.org
NAO_SITE_DIR=/etc/nao/private
NAO_BIND_ADDRESS=127.0.0.1
NAO_HTTPS_PORT=443
NAO_APP_IMAGE=approved-registry.example.org/nao-audit@sha256:<release-digest>
NAO_SCANNER_IMAGE=clamav/clamav@sha256:<approved-digest>
NAO_SCANNER_PLATFORM=linux/amd64
```

The default bind address is loopback. For a direct private-site ingress, set `NAO_BIND_ADDRESS` to the host's authorised interface and allow connections only from approved networks. Alternatively keep loopback and use a site TCP pass-through ingress on port 443. An alternative host port supports this forwarding or a local rehearsal. The public browser origin always uses HTTPS on port 443. Database, scanner, identity administration, token exchange and key endpoints have no published ports.

From the checkout root, define the deployment command for this terminal and verify the installation.

```sh
nao() { docker compose --env-file /etc/nao/site.env -f deployment/compose.yaml -p nao-audit "$@"; }
nao config --quiet
nao pull audit-db identity-db gateway keycloak scanner
nao up -d
nao ps
```

Open the authorised HTTPS address. Verify the certificate and the home page. An anonymous call to `/api/v1/users/current` returns HTTP 401. The public identity management path returns HTTP 404. Confirm the authorised DNS and firewall rules from a user workstation as well as the host. The operator supplies the production realm with named identities. The realm import contains neither users nor passwords. An existing realm is retained on subsequent starts.

## Enrol people and open the portfolio

1. On first installation, configure named identity administrators and MFA through the private administrative channel. For a standalone new Keycloak without an existing administrator, stop all Keycloak processes, run `nao run --rm keycloak bootstrap-admin user --username initial-operator` at an interactive terminal and enter a temporary password when prompted. Then start Keycloak with `nao start keycloak`. Use the operator network or the in-container `/opt/keycloak/bin/kcadm.sh` against the private `/identity` endpoint with an interactive credential prompt. Establish permanent named administrators, verify access and remove the temporary account. Do not expose the admin console or token endpoints on the user gateway. [Keycloak bootstrap and recovery](https://www.keycloak.org/server/bootstrap-admin-recovery)
2. Create or federate named users into realm `nao`. Grant the signed `ADMIN` realm role to the authorised application administrator. Grant ordinary users `WORKSPACE_MEMBER`, then ask them to sign in once so the application can register their verified OIDC identity. Membership alone grants no business function. Use separate named accounts for operators and ordinary audit work.
3. In **User access**, the application administrator grants the first divisional head the correct role and division. Create the approved organisation in the catalogue with that active divisional head. Grant internal users the appropriate business role and scope, and assign each external auditee its approved organisation. Confirm the effective access with named users before accepting real statements.
4. Confirm with Registry the approved allocation, filing and retention procedures. Exercise a complete receipt, team allocation, plan approval, information request and response, management letter, audit report, Registry filing and closure using approved UAT data on a separate installation. Document the intended roles, dates, evidence and sign-off.

The realm template defines a confidential OIDC client, exact callback and logout addresses, S256 PKCE and application-specific claims. Public self-registration is disabled. Declare the site's MFA and enterprise identity policies in Keycloak. Application administrators apply business access policy. Identity operators control federation, authentication and the privileged `ADMIN` role. Realm changes after the initial import require an approved change applied to the live identity store. Replacing the template does not rotate a live client secret.

New installations enable English and French on the sign-in screen. When upgrading an existing operational realm, use a named identity administrator on the private channel. In **Realm settings → Localization**, enable internationalization and add **English** and **French** to the supported languages. Preserve existing languages and the site's default. Save and verify both languages from the application sign-in page. The browser remembers the user's choice for the workspace.

## Operate and monitor

- Monitor gateway HTTPS externally, both database health checks, disk and inode usage, JVM memory, connection pool and transaction latency, upload success or rejection, scanner availability, signature age, scheduled backup results and the age of the last successful restore rehearsal. Each service has an automatic restart policy. Alert routing and on-call contacts belong to the site.
- Keep `NAO_SCAN_REQUIRED=true` in the operational deployment. The application sends uploads to the private scanner on port 3310. Test one ordinary file and an approved harmless antivirus test fixture in UAT. An unavailable scanner must reject uploads. Investigate signature updates and service health before resuming intake.
- Attachments and document history are held in the audit database. The application accepts up to 10 MiB per file and the gateway caps multipart requests at 11 MiB. Measure the site's concurrent session and file-transfer targets, database growth and restoration time using representative data.
- Update trusted certificates before expiry, recreate the gateway to load new secret mounts and check certificate validation from a user workstation. Coordinate live database password changes with the relevant role, mounted credential and service restart. Coordinate OIDC client rotations between the realm and application. Retain the previous working material securely until verification.
- Stage upgrades on a restored test installation. Capture a consistent backup and approve the outage before deploying changed images with `nao up -d`. Verify migrations and workflows. If a schema change is incompatible with the previous release, restore the coordinated backup and its matching release in a separate environment.
- Retention, lawful holds, permitted exports, secondary archive integration, staffing, support hours and recovery objectives depend on site decisions. Apply approved retention rules to databases and encrypted backups. The local Registry filing reference identifies the application dossier. An external registry interface requires its own validated contract.

## Back up and recover

For individual case transfers, Registry staff and internal application administrators can open a filed
or closed mission, select **Documents** and choose **Download Registry package (ZIP)**. The package
includes the filing reference, receipt and team details, requests and answers, decisions in chronological
order and every document version, including superseded originals. The manifest records the original
filenames, states and SHA-256 digest and byte length of every payload. Check the archive's central
directory and reconcile each manifest entry before accepting custody. Use an approved encrypted channel
and record the recipient, transfer and acceptance under the site's Registry procedures. The export itself
downloads to the operator's device. Only the coordinated database backup below can restore the service.

Install Python 3 and OpenSSL 3 on the operator host. The tool requires an RSA recovery recipient certificate capable of key encipherment. Protect its private key separately and rehearse decryption. Keep archives in an access-controlled, immutable off-host repository. Only restore archives from the trusted backup process. The manifest contains aggregate counts, timestamps and checksums and must have the same access policy as the archives.

The backup stops the gateway, application and identity server to obtain a consistent pair of databases. The databases stay up. Schedule this interruption, ensure any external writers are quiesced and prevent simultaneous maintenance commands. The tool restarts the services that were previously active, including after a dump failure. Verify sign-in after the maintenance window. A host crash during backup needs operator recovery with `nao up -d`.

```sh
python3 -B deployment/recovery.py --site /etc/nao/site.env --project nao-audit \
  backup /secure-backups/nao/2027-01-15T1800Z --certificate /etc/nao/recovery-public.pem
```

The final directory appears after both dumps, their encrypted checksums, count inventory and service restart succeed. Transfer the whole directory to protected off-host storage. Do not reuse an existing output path. The logical dump contains all application and identity tables, including document bytes and realm credentials. It excludes database server roles and host configuration. The fresh database bootstrap reinstates the application roles.

1. Prepare an isolated recovery host with the matching application and PostgreSQL major version, a recovered site configuration, and empty volumes. Keep user traffic and identity operators away from this installation. Point the recovery configuration at its own TLS materials and network binding.
2. Start **only** the two empty database services. Restore both archives through the matching project name.

```sh
docker compose --env-file /etc/nao/recovery.env -f deployment/compose.yaml \
  -p nao-recovery-drill up -d --wait audit-db identity-db
python3 -B deployment/recovery.py --site /etc/nao/recovery.env --project nao-recovery-drill \
  restore /secure-backups/nao/2027-01-15T1800Z --certificate /vault/recovery-public.pem \
  --key /vault/recovery-private.pem --passphrase-file /vault/key-passphrase
```

Omit `--passphrase-file` when the site protects the private key by another approved mechanism and it does not require a file passphrase. The tool refuses an occupied database, verifies both hashes and authenticated envelopes before SQL execution, restores each archive in its own transaction and reconciles the selected row counts. After an interrupted restore, inspect the quarantined instance and start a new recovery project with fresh volumes. A failure never authorises deletion of an existing installation.

3. Start the remaining recovery services under the same recovery project. Test the TLS endpoint, sign-in, a representative authorised file and its history, a downloaded attachment and scanner responses. Record restoration time, measured data-loss interval and acceptance results. Route user traffic only after site approval. A different recovery DNS origin requires corresponding OIDC client redirect/logout settings and a matching TLS certificate.
4. Run the self-contained rehearsal periodically on a Docker test host. It creates two randomly named projects, temp certificates and fresh secrets, confirms a clean production startup, restores sentinel rows in both databases and rejects a second restore over existing data. It removes only its disposable projects. The rehearsal does not contact the client, provision users or fetch antivirus signatures.

```sh
python3 -B deployment/check-deployment.py --image nao-audit:<tested-release> --openssl openssl
```

Add `--exercise-scanner --scanner-image clamav/clamav@sha256:<approved-digest>` to also start the
locally cached scanner. This checks that clamd has no published port and sends a clean document from
the application container through the private production network. Optionally add
`--scanner-test-file /secure-uat/approved-antivirus-fixture` to verify a harmless positive detection.
The operator chooses the test fixture. The rehearsal never downloads scanner images. A running
freshclam may contact its signature mirror. [ClamD streaming protocol](https://docs.clamav.net/manual/Usage/ClamdProtocol.html)

For an approved native scanner image of another architecture, set `NAO_SCANNER_PLATFORM` in the
deployment environment and pass the matching `--scanner-platform` to the rehearsal.

The Docker image, backup binaries and archives are release dependencies. Authenticate the release source and preserve a trusted copy of the image referenced by each restore point. [PostgreSQL restore reference](https://www.postgresql.org/docs/18/app-pgrestore.html)
