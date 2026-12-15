"""Sauvegarde coordonnée des deux bases et restauration isolée d'un site NAO.

Les commandes Docker emploient exclusivement les services explicites du projet.
Un jeu validé devient visible par renommage. Toute erreur garde le jeu incomplet
hors du chemin de restauration et la reprise des services est toujours tentée.
"""
import argparse
import fcntl
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from datetime import datetime, timezone
from pathlib import Path


TABLES = {
    "audit-db": ("audit_assignment", "audit_document", "audit_event", "identity_profile", "databasechangelog"),
    "identity-db": ("realm", "user_entity"),
}
WRITERS = ("gateway", "app", "keycloak")


def run(command, **kwargs):
    """Ne journalise ni le contenu d'une archive ni les diagnostics SQL contenant des données."""
    return subprocess.run(command, check=True, stderr=subprocess.DEVNULL, **kwargs)


def compose(args):
    return ["docker", "compose", "--env-file", str(args.site), "-f",
            str(Path(__file__).with_name("compose.yaml")), "-p", args.project]


def postgres(args, service, *command):
    return [*compose(args), "exec", "-T", service, *command]


def scalar(args, service, query):
    result = run(postgres(args, service, "psql", "-X", "-At", "-v", "ON_ERROR_STOP=1",
                          "-U", "nao", "-d", "nao", "-c", query), capture_output=False, stdout=subprocess.PIPE)
    return result.stdout.decode().strip()


def counts(args, service):
    # N'interroger que des tables connues ; aucun enregistrement ni identifiant ne quitte la base.
    return {table: int(scalar(args, service, f"SELECT count(*) FROM {table}")) for table in TABLES[service]}


def digest(path):
    hasher = hashlib.sha256()
    with path.open("rb") as contents:
        for block in iter(lambda: contents.read(1024 * 1024), b""):
            hasher.update(block)
    return hasher.hexdigest()


def pipe(first, second, output=None):
    """Contrôle les deux processus : un dump interrompu peut néanmoins être chiffré avec succès."""
    with subprocess.Popen(first, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL) as writer:
        try:
            with writer.stdout:
                run(second, stdin=writer.stdout, stdout=output)
        finally:
            if writer.wait() != 0:
                raise RuntimeError("Data stream failed; the archive or restore must be discarded.")


def active(args):
    data = run([*compose(args), "ps", "--services", "--status", "running"], stdout=subprocess.PIPE)
    return set(data.stdout.decode().splitlines())


def backup(args):
    if args.destination.exists():
        raise ValueError("The output directory already exists.")
    # Le répertoire temporaire voisin et le renommage final partagent le même système de fichiers.
    staging = Path(tempfile.mkdtemp(prefix=".nao-incomplete-", dir=args.destination.parent))
    live = active(args)
    if not set(TABLES).issubset(live):
        staging.rmdir()
        raise ValueError("Both database services must be running.")
    resume = [service for service in WRITERS if service in live]
    try:
        try:
            if resume:
                run([*compose(args), "stop", *resume], stdout=subprocess.DEVNULL)
            if active(args).intersection(WRITERS):
                raise RuntimeError("Writers are still running.")
            manifest = {"format": 1, "created": datetime.now(timezone.utc).isoformat(), "databases": {}}
            for service in TABLES:
                archive = staging / (service + ".cms")
                dump = postgres(args, service, "pg_dump", "-U", "nao", "-d", "nao", "-Fc",
                                "--no-owner", "--no-acl")
                # CMS GCM authentifie et chiffre le contenu. La clé privée reste sur le site de reprise.
                with archive.open("xb") as output:
                    pipe(dump, [args.openssl, "cms", "-encrypt", "-binary", "-stream", "-outform",
                                "DER", "-aes-256-gcm", str(args.certificate)], output)
                manifest["databases"][service] = {"sha256": digest(archive), "counts": counts(args, service)}
            (staging / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf8")
        finally:
            if resume:
                run([*compose(args), "start", *resume], stdout=subprocess.DEVNULL)
        staging.rename(args.destination)
    finally:
        if staging.exists():
            shutil.rmtree(staging)


def restore(args):
    # Une remise en place utilise des volumes vierges et un nom distinct ; elle ne doit jamais
    # effacer des tables, ni supprimer des volumes à la suite d'une erreur.
    if not re.fullmatch(r"nao-recovery-[a-z0-9][a-z0-9-]*", args.project):
        raise ValueError("Restore requires a separate nao-recovery-* Compose project.")
    inventory = run([*compose(args), "ps", "--all", "--services"], stdout=subprocess.PIPE)
    # Un service en redémarrage automatique peut réapparaître entre deux lectures de son état.
    # Dans un projet de restauration vierge, aucun conteneur applicatif ne doit encore exister.
    if active(args) != set(TABLES) or set(inventory.stdout.decode().splitlines()) != set(TABLES):
        raise ValueError("Only the two recovery database containers may exist and both must be running.")
    for service in TABLES:
        # Refuser aussi les vues, séquences et schémas partiels d'une remise en place antérieure.
        query = ("SELECT count(*) FROM pg_namespace n WHERE n.nspname NOT LIKE 'pg_%' "
                 "AND n.nspname <> 'information_schema' AND (n.nspname <> 'public' OR "
                 "EXISTS (SELECT 1 FROM pg_class c WHERE c.relnamespace=n.oid) OR "
                 "EXISTS (SELECT 1 FROM pg_proc p WHERE p.pronamespace=n.oid))")
        if scalar(args, service, query) != "0":
            raise ValueError("A target database already contains user objects.")
    manifest = json.loads((args.source / "manifest.json").read_text(encoding="utf8"))
    if manifest["format"] != 1 or set(manifest["databases"]) != set(TABLES):
        raise ValueError("Invalid archive manifest.")
    commands = {}
    for service, tables in TABLES.items():
        item = manifest["databases"][service]
        archive = args.source / (service + ".cms")
        if set(item["counts"]) != set(tables) or digest(archive) != item["sha256"]:
            raise ValueError("Archive checksum or count inventory does not match the manifest.")
        commands[service] = [args.openssl, "cms", "-decrypt", "-binary", "-inform", "DER",
                             "-in", str(archive), "-recip", str(args.certificate), "-inkey", str(args.key)]
        if args.passphrase_file:
            commands[service].extend(["-passin", "file:" + str(args.passphrase_file)])
        # Vérifier intégralement les deux enveloppes avant de confier le premier SQL à PostgreSQL.
        run(commands[service], stdout=subprocess.DEVNULL)
    for service in TABLES:
        writer = postgres(args, service, "pg_restore", "--no-owner", "--no-acl", "--single-transaction",
                          "--exit-on-error", "-U", "workspace", "-d", "nao")
        pipe(commands[service], writer, subprocess.DEVNULL)
        if counts(args, service) != manifest["databases"][service]["counts"]:
            raise RuntimeError("The restored record counts differ from the backup inventory.")


def main():
    parser = argparse.ArgumentParser(description="NAO coordinated encrypted backup and isolated restore.")
    parser.add_argument("--site", type=Path, required=True, help="Site Compose environment file")
    parser.add_argument("--project", required=True, help="Explicit Compose project name")
    parser.add_argument("--openssl", default="openssl", help="OpenSSL 3 executable")
    commands = parser.add_subparsers(dest="operation", required=True)
    create = commands.add_parser("backup")
    create.add_argument("destination", type=Path, help="New directory under a private backup location")
    recover = commands.add_parser("restore")
    recover.add_argument("source", type=Path)
    recover.add_argument("--key", type=Path, required=True, help="Recovery RSA private key")
    recover.add_argument("--passphrase-file", type=Path, help="Optional protected RSA key passphrase file")
    for command in (create, recover):
        command.add_argument("--certificate", type=Path, required=True, help="Recovery recipient RSA X.509 certificate")
    args = parser.parse_args()
    os.umask(0o077)
    try:
        version = run([args.openssl, "version"], stdout=subprocess.PIPE).stdout
        if not version.startswith(b"OpenSSL 3."):
            raise ValueError("Use OpenSSL 3 for authenticated AES-GCM CMS archives.")
        # Deux sauvegardes concurrentes pourraient redémarrer les écrivains pendant le second dump.
        # Le verrou du fichier de site est libéré par le noyau même si le processus est interrompu.
        with args.site.open("rb") as site_lock:
            try:
                fcntl.flock(site_lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError as busy:
                raise RuntimeError("Another backup or restore is active for this site.") from busy
            if args.operation == "backup":
                backup(args)
            else:
                restore(args)
    except (OSError, KeyError, ValueError, RuntimeError, subprocess.SubprocessError) as failure:
        # Ne pas inclure les paramètres d'une commande échouée : elle peut désigner un emplacement confidentiel.
        if isinstance(failure, (ValueError, RuntimeError)) and not isinstance(failure, json.JSONDecodeError):
            print(str(failure), file=sys.stderr)
        else:
            print("Operation failed. Check the database services, input files and protected operator logs.",
                  file=sys.stderr)
        return 1
    print("Backup completed." if args.operation == "backup" else "Restore completed; record counts verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
