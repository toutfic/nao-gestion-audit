"""Recette sur un déploiement jetable à sept identités, isolé de la démonstration de l'utilisateur.

Le port, le projet Compose, ses volumes et ses mots de passe sont propres à l'exécution. Le script
traverse la passerelle et le SSO réels. L'image applicative doit déjà être construite localement.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
import io
import json
import os
from pathlib import Path
import runpy
import secrets
import socket
import subprocess
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.request import urlopen
from uuid import uuid4
import zipfile

HERE = Path(__file__).resolve().parent


def check(image, scanner_image, scanner_platform, training=False):
    """Le modèle d'import et les données de test sont indépendants des espaces lancés par l'utilisateur."""
    with tempfile.TemporaryDirectory(prefix="nao-commission-") as directory:
        check_instance(image, scanner_image, scanner_platform, training, Path(directory))


def check_instance(image, scanner_image, scanner_platform, training, state):
    from smoke import ORIGIN
    launcher = runpy.run_path(str(HERE / "run"))
    training_accounts = json.loads((HERE / "training/accounts.json").read_text(encoding="utf-8"))
    # Seule la formation utilise les exemples affichés. L'autre recette produit des
    # identifiants jetables pour vérifier l'isolation sans ouvrir un fichier privé existant.
    accounts = training_accounts if training else {name: secrets.token_urlsafe(26) for name in launcher["ACCOUNTS"]}
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    host = "127.0.0.1" if training else "localhost"
    origin = f"http://{host}:{port}"
    if port in (8080, 8081) or origin == ORIGIN:
        raise RuntimeError("Expected a disposable local port.")
    project = "nao-commission-" + uuid4().hex[:14]
    config = dict(os.environ, NAO_PUBLIC_ORIGIN=origin, NAO_HOST=f"{host}:{port}", NAO_PORT=str(port),
                  NAO_SCHEME="http", NAO_COOKIE_SECURE="false")
    for key in ("NAO_AUDIT_DB_BOOTSTRAP", "NAO_AUDIT_DB_PASSWORD", "NAO_IDENTITY_DB_BOOTSTRAP",
                "NAO_IDENTITY_DB_PASSWORD", "NAO_OIDC_SECRET"):
        config[key] = secrets.token_urlsafe(36)
    sources = ["-f", str(HERE / "compose.yaml")]
    if training:
        config["NAO_TRAINING_REALM"] = str(launcher["write_training_realm"](state))
        sources += ["-f", str(HERE / "training/compose.yaml")]
    for name in accounts:
        config["NAO_" + name.upper().replace("-", "_") + "_PASSWORD"] = "" if training else accounts[name]
    overrides = f'services:\n  app:\n    image: {json.dumps(image)}\n  gateway:\n    ports: !override ["127.0.0.1:{port}:8080"]\n'
    if scanner_image:
        # Le scanner n'est pas une dépendance de démarrage : éprouver d'abord un dépôt avec le moteur indisponible.
        overrides = overrides.replace("  gateway:", "    environment:\n      NAO_SCAN_REQUIRED: 'true'\n      NAO_SCAN_HOST: scanner\n  gateway:")
        overrides += f"  scanner:\n    image: {json.dumps(scanner_image)}\n    platform: {json.dumps(scanner_platform)}\n    networks: [application]\n"
    def compose(*args):
        # L'override remplace uniquement l'image et le port. La sortie des conteneurs ne contient aucun résultat de recette.
        subprocess.run(["docker", "compose", *sources, "-f", "-", "-p", project, *args],
                       env=config, input=overrides, text=True, capture_output=True, check=True)
    try:
        compose("up", "-d", "--pull", "never", "--no-build", "gateway")
        deadline = time.monotonic() + 240
        while time.monotonic() < deadline:
            try:
                with urlopen(origin + "/oauth2/authorization/nao", timeout=4) as page:
                    if b"kc-form-login" in page.read(256_000):
                        break
            except (OSError, HTTPError, URLError):
                pass
            time.sleep(2)
        else:
            raise RuntimeError("The isolated sign-in page did not start.")
        with urlopen(origin + "/demo/presenter-accounts.json", timeout=5) as page:
            assert page.headers.get_content_type() == "application/json"
            assert page.headers.get("Cache-Control") == "no-store"
            assert page.headers.get("Cross-Origin-Resource-Policy") == "same-origin"
            assert json.load(page) == training_accounts
        if not training:
            assert all(accounts[name] != training_accounts[name] for name in accounts)
        workflow = runpy.run_path(str(HERE / "check-workflow.py"))
        if scanner_image:
            intake = workflow["Session"]("registry", accounts["registry"], origin)
            count = intake.call("/assignments")["count"]
            submission = str(uuid4())
            def deposit():
                return intake.upload("/assignments", "intake-check.txt", submission,
                                    **{"organisation-id": "laguna", "period": "Scanner commissioning"})
            workflow["expect_status"](503, deposit)
            assert intake.call("/assignments")["count"] == count
            compose("up", "-d", "--pull", "never", "scanner")
            limit = time.monotonic() + 240
            while time.monotonic() < limit:
                try:
                    assert deposit()["status"] == "RECEIVED"
                    break
                except HTTPError as error:
                    if error.code != 503: raise
                    time.sleep(2)
            else:
                raise RuntimeError("Clean receipt was not accepted after the scanner started.")
            assert intake.call("/assignments")["count"] == count + 1
            print("PASS authenticated receipt rejected while scanner unavailable and accepted once after recovery")
        users, closed = workflow["run"](accounts, origin)
        deny = workflow["expect_status"]
        admin, delegate, registry = users["admin"], users["auditee"], users["registry"]
        def change(session, path, method, payload):
            return session.call(path, method, json.dumps(payload).encode(), "application/json")
        # Le ZIP livré par le vrai proxy comprend les pièces et les décisions, et reste interdit à l'organisme.
        archive_path = closed + "/registry-packages/current"
        with zipfile.ZipFile(io.BytesIO(registry.call(archive_path, raw=True))) as archive:
            assert "manifest.json" in archive.namelist() and archive.testzip() is None
        deny(403, lambda: delegate.call(archive_path, raw=True))
        org = change(admin, "/organisations", "POST", dict(id="commissioning", name="Commissioning authority",
                     divisionHead="division-head", approved=True, ministry=False, referenceRequired=False, reviewRequired=True))
        assert org["division"] == "North"
        assert any(x["id"] == org["id"] for x in registry.call("/catalogues/current")["organisations"])
        assert all(x["id"] != org["id"] for x in delegate.call("/catalogues/current")["organisations"])
        deny(403, lambda: delegate.call("/organisations"))
        form = admin.call("/receipt-forms/current")
        form["fields"].append(dict(key="fund", label="Fund", type="TEXT", choices=[], archived=False, required=True))
        published = change(admin, "/receipt-forms/current", "PUT", form)
        assert published["revision"] > form["revision"]
        deny(409, lambda: change(admin, "/receipt-forms/current", "PUT", form))
        # Même appel multipart qu'Angular. La nouvelle mission fige son formulaire et le visa choisi
        # avant que le portefeuille ne soit retiré des futures réceptions.
        receipt = {"organisation-id": org["id"], "period": "Commissioning year",
                   "receipt-fields": {"revision": published["revision"], "values": {"fund": "General fund"}}}
        case = registry.upload("/assignments", "accounts.txt", str(uuid4()), **receipt)
        path = "/assignments/" + case["id"]
        assert case["reviewRequired"] and case["receiptFields"]["fields"][0]["value"] == "General fund"
        org["approved"] = False
        change(admin, "/organisations/commissioning", "PUT", org)
        head, lead, committee = (users[name] for name in ("division-head", "team-leader", "committee"))
        head.act(path, "ASSIGN_TEAM", personIds=["team-leader", "auditor"])
        lead.act(path, "SAVE_PLAN", text="Check the approved fund statement.")
        lead.act(path, "SUBMIT_PLAN")
        committee.act(path, "APPROVE_PLAN")
        lead.act(path, "COMPLETE_FIELDWORK")
        lead.act(path, "CREATE_LETTER", text="Reviewed fund statement.")
        report = lead.upload(path + "/documents", "fund-report.txt", kind="AUDIT_REPORT")
        for document in report["documents"]:
            if document["kind"] not in ("MANAGEMENT_LETTER", "AUDIT_REPORT"):
                continue
            item = {"documentId": document["id"]}
            deny(403, lambda: lead.act(path, "ISSUE_DOCUMENT", **item))
            lead.act(path, "SUBMIT_DOCUMENT", **item)
            committee.act(path, "APPROVE_DOCUMENT", **item)
            lead.act(path, "ISSUE_DOCUMENT", **item)
        registry.act(path, "FILE_REGISTRY")
        assert registry.act(path, "CLOSE")["status"] == "CLOSED"
        print("PASS custom receipt, historical portfolio, mandatory independent review and second closure")
        updates = admin.call("/users")["data"]
        account = next(row for row in updates if row["username"] == "auditor")
        change(admin, "/users/auditor/permissions/current", "PUT", dict(roles=["COMMITTEE"], revision=account["grantRevision"]))
        assert users["auditor"].call("/users/current")["roles"] == ["COMMITTEE"]
        # Sept sessions indépendantes interrogent le tableau en parallèle sur leurs périmètres réels.
        with ThreadPoolExecutor(max_workers=len(users)) as pool:
            snapshots = list(pool.map(lambda s: s.call("/dashboards/current"), users.values()))
        assert all("stages" in snapshot and "openRequests" in snapshot for snapshot in snapshots)
        print("PASS operational dashboard, seven concurrent sessions, permissions, portfolio, forms and Registry archive")
    finally:
        # Le nom provient exclusivement de l'UUID local ; aucun projet ni volume permanent n'est ciblé.
        compose("down", "--volumes", "--remove-orphans")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--image", required=True)
    parser.add_argument("--scanner-image", help="Run the intake with a locally available official ClamAV image")
    parser.add_argument("--scanner-platform", default="linux/amd64")
    parser.add_argument("--training", action="store_true", help="Test the public samples in a separate temporary training realm")
    args = parser.parse_args()
    check(args.image, args.scanner_image, args.scanner_platform, args.training)
