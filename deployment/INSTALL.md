# Install NAO Audit Workspace

This release contains a complete application JAR. Spring Boot serves the compiled Angular interface from that JAR. The runtime image can be assembled on a compatible Docker host with no application source checkout, JDK, Maven, Node.js or Angular tools.

## Verify the release

Obtain the ZIP and its SHA-256 fingerprint through trusted release channels. Check the outer file before extraction and compare the result with the expected fingerprint. Then verify the files in the extracted directory.

```sh
sha256sum NAO-Audit-Workspace.zip
unzip NAO-Audit-Workspace.zip
cd NAO-Audit-Workspace
sha256sum -c SHA256SUMS
```

On macOS use `shasum -a 256` in place of `sha256sum`. The file `release.json` records the source application image ID and architecture, the Java runtime reference and the digest of the JAR extracted from that image. An intact digest validates file integrity. Keep the independently received release fingerprint with the change approval.

## Assemble the runtime

Use a Linux container host supported by the packaged Eclipse Temurin runtime and a Docker Compose installation. Preload the approved base and supporting images or arrange access to the site's trusted mirror. Build the local runtime image from the `runtime` directory.

```sh
docker build --tag nao-audit-release:installed runtime
docker run --rm --network none --entrypoint sha256sum nao-audit-release:installed /app/audit.jar
```

Compare the JAR hash with the `runtime/audit.jar` entry in `SHA256SUMS`. The application image has no client credentials or live records. The operational profile starts with an empty portfolio and identity realm. The optional demo migrations carried in the tested JAR are inactive in that profile.

## Configure and start the service

Follow the [operations guide](deployment/README.md) for the private DNS name, HTTPS certificate, site-generated secrets, image selection, scanner, identities and first approved portfolio. On a single host retaining the locally built image, set `NAO_APP_IMAGE=nao-audit-release:installed` in the site environment and retain its image ID in the change record. For a site-managed registry, use the approved published image digest. Supply and record the approved scanner image digest. Prepare each prerequisite image before the following commands if your installation is disconnected from a registry.

```sh
docker compose --env-file /etc/nao/site.env -f deployment/compose.yaml -p nao-audit config --quiet
docker compose --env-file /etc/nao/site.env -f deployment/compose.yaml -p nao-audit up -d --pull never
docker compose --env-file /etc/nao/site.env -f deployment/compose.yaml -p nao-audit ps
```

Validate the HTTPS endpoint, sign-in, role-based access, scanner behaviour, a complete audit workflow, and an isolated backup restoration before opening the site. Python 3 and OpenSSL 3 are needed on the operator host for the packaged recovery tools. Site-specific identities, policies and acceptance criteria remain under site control.

The [user guide](docs/user-guide.md) covers the interface. The [portfolio guide](docs/portfolio-management.md) covers organisation settings and independent document review. The [workflow description](docs/audit-workflow.md) and [BPMN process diagrams](docs/workflows.bpmn) accompany the operational walkthrough.
