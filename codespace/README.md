# Run the audit workspace

Open the repository in a GitHub Codespace and run from its root:

```sh
./codespace/run
```

The launcher starts two workspaces and prints both addresses when ready. In Codespaces, open **Ports → 8080 → Open in Browser** for the private workspace or **Ports → 8081 → Open in Browser** for training. Keep both ports **Private**. Locally use the exact addresses [localhost:8080](http://localhost:8080) and [127.0.0.1:8081](http://127.0.0.1:8081) so that each session has its own browser cookies. The Codespace supplies Docker Compose and Python. A local machine needs Docker with Compose, Python 3.10+ and both ports available. The development container requests 4 CPUs, 16 GB memory and 32 GB storage. The first build downloads container images and application dependencies.

## Sign in

The sign-in page lists the seven public training accounts and their passwords. Choose an account to fill in the sign-in form for the training workspace, then click **Sign in**. Choosing a training account from port 8080 opens port 8081. Sign out of the training workspace to demonstrate another role. Separate browser profiles let you demonstrate two training roles at once.

The training workspace has its own fictional assignments, identity service, session and databases. Everyone with access to port 8081 can use its seven accounts. Its sign-in form and initial identity realm use the same public examples from `training/accounts.json`. The private workspace on port 8080 keeps its previous records and credentials. Enter your private credentials there to continue an existing assignment.

| Username | Responsibility |
| --- | --- |
| `registry` | Register financial statements, file completed records and close assignments. |
| `division-head` | Allocate the approved portfolio to team leaders and auditors. |
| `team-leader` | Plan and lead fieldwork, review evidence and prepare outputs. |
| `auditor` | Work on assigned audits and handle requests and evidence. |
| `committee` | Review plans submitted to the Monitoring Committee. |
| `auditee` | Submit financial statements and respond on behalf of the fictional Laguna organisation. |
| `admin` | Use administrative functions within the application. |

The app and its branded sign-in form share one origin. Spring owns the confidential OIDC client and browser session. Keycloak holds the credentials and enforces an S256 proof key at sign-in. The gateway forwards the authentication routes and theme assets. The management console and token endpoint are internal. The realm import assigns application roles, division and organisation. Only the identity administrator can edit those profile attributes. Registering a different public address requires updating the realm client and matching Spring configuration together.

## Stop, resume and retain data

```sh
./codespace/run status
./codespace/run stop
./codespace/run
```

These commands apply to both workspaces. Each Compose project has its own audit and identity volumes. Stopping keeps the users, assignments and document contents in each project. The first start imports its realm. Later starts preserve the existing realm and records. When backing up or moving either workspace, keep its volumes with its own local configuration. The private workspace uses `codespace/.local` and the training workspace uses `codespace/training/.local`. Both hold private service credentials and are excluded from Git and the container build context. Only the versioned public examples are served by the preview gateways. The launcher checks each sign-in page and verifies that an anonymous request to `GET /api/v1/users/current` returns HTTP 401.

On older previews, the launcher briefly restarts the identity service once to enable English and French. Existing users and the configured default language are preserved. If the launcher reports a failed revocation, keep `codespace/.local/locale-upgrade.json` private and rerun `./codespace/run` to finish.

Codespaces terminates HTTPS on a different forwarded hostname for each workspace. Both projects bind their gateway to the host loopback interface and enable the `demo` Liquibase context. Production hosting, persistence, backups, identity integration and load targets require site-specific configuration.

For a local installation, `python3 codespace/smoke.py` checks sign-in through the real web form, the application role and organisation or division for all seven accounts, and session termination. It expects the localhost origin and reads the local credentials privately.

[GitHub port forwarding](https://docs.github.com/en/codespaces/developing-in-a-codespace/forwarding-ports-in-your-codespace) · [Keycloak hostname configuration](https://www.keycloak.org/server/hostname) · [Realm import behaviour](https://www.keycloak.org/server/importExport)
## Release rehearsal

From the repository root, run the following commands to test the full audit lifecycle, live profile updates, portfolio administration, form publishing and Registry export in a disposable local installation. The test uses a random project and port and removes only its own volumes when it finishes. Supply a locally available scanner image to verify that an outage rolls back intake and that the same receipt succeeds after the engine recovers.

```sh
docker build --tag nao-audit-release:local .
python3 -B codespace/check-installation.py --image nao-audit-release:local --scanner-image clamav/clamav:stable
python3 -B codespace/check-installation.py --training --image nao-audit-release:local
```

Use the [operations guide](../deployment/README.md) to deploy an empty installation with site identities and HTTPS, and to exercise backup and recovery.
