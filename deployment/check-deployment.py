"""Exercice d'exploitation sur deux projets jetables, sans connexion à un site client.

Le certificat et les identités techniques sont propres à l'exercice. Aucune base de production
ni volume déjà présent n'est utilisé. L'archive et les deux projets disparaissent à la fin.
"""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
import uuid


def command(*args, check=True, content=None):
    return subprocess.run(args, check=check, input=content, capture_output=True)


def ready(probe, description, attempts=120):
    for _ in range(attempts):
        if probe():
            return
        time.sleep(1)
    raise RuntimeError("Timed out waiting for " + description)


def exercise_scanner(compose, test_file):
    """Exerce le protocole ClamD depuis le conteneur applicatif réel, sur le seul réseau privé scans."""
    command(*compose, "up", "-d", "--pull", "never", "scanner")
    # EXPOSE dans l'image déclare un port sans l'ouvrir. Inspecter les liaisons réellement
    # créées par le moteur évite de confondre le pseudo-port ":0" de certaines versions Compose.
    scanner = command(*compose, "ps", "-q", "scanner").stdout.decode().strip()
    published = command("docker", "inspect", "--format",
                        '{{json (index .NetworkSettings.Ports "3310/tcp")}}', scanner).stdout
    if json.loads(published):
        raise RuntimeError("The antivirus unexpectedly publishes its protocol on the host.")
    connection = [*compose, "exec", "-T", "app", "/bin/busybox", "nc", "-w", "8", "scanner", "3310"]
    def query(data):
        return command(*connection, content=data, check=False).stdout.rstrip(b"\x00\n")
    ready(lambda: query(b"zPING\x00") == b"PONG", "the private ClamAV listener", attempts=240)
    if not query(b"zVERSION\x00").startswith(b"ClamAV "):
        raise RuntimeError("The scanner did not identify its engine.")
    def scan(content):
        framed = b"zINSTREAM\x00" + struct.pack("!I", len(content)) + content + bytes(4)
        return query(framed)
    if scan(b"Fictional financial records for the isolated scanner rehearsal.") != b"stream: OK":
        raise RuntimeError("The private scanner failed to validate a clean attachment.")
    # Une éventuelle pièce standard de test est fournie par l'opérateur, jamais écrite sur un volume métier.
    if test_file and not scan(test_file.read_bytes()).endswith(b" FOUND"):
        raise RuntimeError("The operator's approved antivirus test fixture did not trigger detection.")
    print("PASS: private ClamAV listener, engine identity and clean document stream.", flush=True)


def exercise(args, temp):
    directory = Path(__file__).resolve().parent
    source = "nao-drill-" + uuid.uuid4().hex[:12]
    target = "nao-recovery-" + uuid.uuid4().hex[:12]
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    host = "nao-drill.invalid"
    files = ("audit-bootstrap", "identity-bootstrap", "audit-password", "identity-password", "oidc-secret")
    for name in files:
        (temp / name).write_text(secrets.token_urlsafe(48), encoding="ascii")
        # Le répertoire temporaire privé limite l'accès hôte ; les UID différents dans les montages
        # Compose doivent pouvoir lire individuellement les seuls fichiers attribués à leur service.
        (temp / name).chmod(0o444)
    command(args.openssl, "req", "-x509", "-newkey", "rsa:3072", "-noenc", "-days", "1", "-subj",
            "/CN=" + host, "-addext", "subjectAltName=DNS:" + host, "-out", str(temp / "tls-chain.pem"),
            "-keyout", str(temp / "tls.key"))
    command(args.openssl, "req", "-x509", "-newkey", "rsa:3072", "-noenc", "-days", "1", "-subj",
            "/CN=Restore drill", "-out", str(temp / "recovery.pem"), "-keyout", str(temp / "recovery.key"))
    site = temp / "site.env"
    site.write_text(f"NAO_HOST={host}\nNAO_HTTPS_PORT={port}\nNAO_SITE_DIR={temp}\n"
                    f"NAO_APP_IMAGE={args.image}\nNAO_SCANNER_IMAGE={args.scanner_image}\n"
                    f"NAO_SCANNER_PLATFORM={args.scanner_platform}\n", encoding="utf8")
    docker = ["docker", "compose", "-f", str(directory / "compose.yaml"), "--env-file", str(site)]
    src = [*docker, "-p", source]
    dst = [*docker, "-p", target]
    for compose in (src, dst):
        command(*compose, "config", "--quiet")
        if command(*compose, "ps", "-aq").stdout.strip():
            raise RuntimeError("The exercise requires fresh Compose project names.")
    sql = ["psql", "-X", "-At", "-v", "ON_ERROR_STOP=1", "-U", "nao", "-d", "nao", "-c"]
    def scalar(db, query):
        return command(*src, "exec", "-T", db, *sql, query, check=False).stdout.strip()
    try:
        # Le moteur antiviral et son téléchargement de signatures sont contrôlés séparément.
        # Cette recette exerce le TLS, les schémas métier et identité, et la reprise des volumes.
        command(*src, "up", "-d", "--pull", "never", "gateway")
        curl = ["curl", "-sS", "-o", os.devnull, "-w", "%{http_code}", "--max-time", "3", "--noproxy", "*",
                "--cacert", str(temp / "tls-chain.pem"), "--resolve", f"{host}:{port}:127.0.0.1"]
        def status(path):
            return command(*curl, f"https://{host}:{port}{path}", check=False).stdout
        ready(lambda: status("/") == b"200", "TLS and the application")
        if (status("/api/v1/users/current") != b"401" or status("/identity/admin/") != b"404"
                or status("/demo/presenter-accounts.json") != b"404"):
            raise RuntimeError("Public ingress or anonymous application access differs from policy.")
        ready(lambda: scalar("identity-db", "SELECT count(*) FROM realm WHERE name='nao'") == b"1",
              "clean identity realm")
        # La redirection OIDC vise le port public 443 ; --connect-to le relie au port éphémère
        # du projet jetable tout en vérifiant le certificat et l'en-tête Host réel.
        login = ["curl", "-fsSL", "--noproxy", "*", "--max-time", "8", "--cacert", str(temp / "tls-chain.pem"),
                 "--connect-to", f"{host}:443:127.0.0.1:{port}", f"https://{host}/oauth2/authorization/nao"]
        ready(lambda: b'id="kc-form-login"' in command(*login, check=False).stdout, "branded login over HTTPS")
        # La bascule passe par Spring puis par le vrai thème de l'identité. L'assistant de comptes
        # appartient au seul thème enfant des Codespaces et doit être absent des deux formulaires de production.
        for language in ("en", "fr"):
            # Les deux en-têtes chargent les mêmes images publiques embarquées dans le JAR.
            if status(f"/assets/languages/flag-{language}.svg") != b"200":
                raise RuntimeError("A language flag is unavailable on the public sign-in page.")
            address = login[-1] + "?ui_locales=" + language
            page = command(*login[:-1], address).stdout
            if (f'lang="{language}"'.encode() not in page or b'js/language-header.js' not in page
                    or b'js/workspace-locale.js' not in page or b'css/language-header.css' not in page
                    or b'js/training-accounts.js' in page or b'js/demo-login.js' in page
                    or b'id="kc-form-login"' not in page):
                raise RuntimeError("Incorrect language or unexpected presentation helper on the operational sign-in form.")
        print("PASS: branded English and French sign-in pages without the demo account helper.")
        if args.exercise_scanner:
            exercise_scanner(src, args.scanner_test_file)
        audit = "SELECT (SELECT count(*) FROM audit_assignment), (SELECT count(*) FROM identity_profile), " \
                "(SELECT count(*) FROM audit_portfolio)"
        if scalar("audit-db", audit) != b"0|0|0":
            raise RuntimeError("Production setup contains unapproved sample business or identity data.")
        if scalar("identity-db", "SELECT count(*) FROM user_entity WHERE realm_id=(SELECT id FROM realm WHERE name='nao')") != b"0":
            raise RuntimeError("New production realm unexpectedly contains users.")
        # Les deux bases reçoivent un témoin inoffensif pour détecter une restauration partielle.
        for db in ("audit-db", "identity-db"):
            command(*src, "exec", "-T", db, *sql,
                    "CREATE TABLE recovery_probe(id integer PRIMARY KEY); INSERT INTO recovery_probe VALUES (71)")
        cli = [sys.executable, "-B", str(directory / "recovery.py"), "--openssl", args.openssl, "--site", str(site)]
        certificate = ["--certificate", str(temp / "recovery.pem")]
        archive = str(temp / "backup")
        backup = [*cli, "--project", source, "backup", archive, *certificate]
        with site.open("rb") as competing:
            fcntl.flock(competing, fcntl.LOCK_EX)
            if command(*backup, check=False).returncode == 0:
                raise RuntimeError("A concurrent operation acquired the site under another maintenance lock.")
        command(*backup)
        ready(lambda: status("/") == b"200", "automatic service restart after the backup")
        command(*dst, "up", "-d", "--wait", "--pull", "never", "audit-db", "identity-db")
        restore = [*cli, "--project", target, "restore", archive, *certificate, "--key", str(temp / "recovery.key")]
        # Simuler une enveloppe altérée avec un manifeste dont le hash a été recalculé. Les deux
        # enveloppes doivent être authentifiées avant qu'une seule table soit restaurée.
        damaged = temp / "damaged"
        shutil.copytree(archive, damaged)
        second = damaged / "identity-db.cms"
        with second.open("r+b") as contents:
            contents.seek(second.stat().st_size // 2)
            previous = contents.read(1)[0]
            contents.seek(-1, os.SEEK_CUR)
            contents.write(bytes([previous ^ 1]))
        descriptor = damaged / "manifest.json"
        inventory = json.loads(descriptor.read_text(encoding="utf8"))
        inventory["databases"]["identity-db"]["sha256"] = hashlib.sha256(second.read_bytes()).hexdigest()
        descriptor.write_text(json.dumps(inventory), encoding="utf8")
        altered = [str(damaged) if arg == archive else arg for arg in restore]
        if command(*altered, check=False).returncode == 0:
            raise RuntimeError("Tampered archive passed the authenticated restore gate.")
        command(*restore)
        for db in ("audit-db", "identity-db"):
            row = command(*dst, "exec", "-T", db, *sql, "SELECT id FROM recovery_probe").stdout.strip()
            if row != b"71":
                raise RuntimeError("A recovered database lost its sentinel.")
        if command(*restore, check=False).returncode == 0:
            raise RuntimeError("An existing recovery database accepted a second restore.")
        print("PASS: clean production, branded HTTPS login, protected ingress, encrypted backup, restart, tamper rejection, dual restore and overwrite guard.")
    finally:
        # Seuls les noms aléatoires de cet exercice figurent ici ; le nom d'un projet utilisateur est impossible.
        for compose in (dst, src):
            command(*compose, "down", "--volumes", "--remove-orphans", check=False)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--image", required=True, help="A locally available, tested NAO application image")
    parser.add_argument("--openssl", default="openssl", help="OpenSSL 3 executable")
    parser.add_argument("--exercise-scanner", action="store_true", help="Run the already cached production ClamAV image")
    parser.add_argument("--scanner-image", default="clamav/clamav:stable", help="Local signature-bearing scanner image")
    parser.add_argument("--scanner-platform", default="linux/amd64", help="Platform of the site-approved scanner image")
    parser.add_argument("--scanner-test-file", type=Path, help="Optional approved harmless antivirus test fixture")
    options = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="nao-operations-") as sandbox:
        try:
            exercise(options, Path(sandbox))
        except subprocess.CalledProcessError as exc:
            # Les diagnostics PostgreSQL peuvent contenir des données ; ne sortir que l'étape et un statut sûr.
            safe = " ".join(str(part) for part in exc.cmd[:2])
            raise SystemExit("Exercise failed in " + safe + f" (exit {exc.returncode}).")
