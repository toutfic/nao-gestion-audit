"""Construit une livraison à partir du JAR exact d'une image NAO locale déjà testée.

Les seules entrées admises sont les fichiers versionnables explicitement nommés
et le JAR copié depuis un conteneur jamais démarré. Les données du site, les secrets
de configuration, les volumes et l'historique Docker restent hors de l'archive.
"""
import argparse
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parent.parent
PREFIX = "NAO-Audit-Workspace/"
# Les chemins du thème sont imposés par deployment/compose.yaml. Une nouvelle
# ressource du thème ou un nouveau guide demande une revue de cette liste.
FILES = (
    "deployment/compose.yaml",
    "deployment/init-store.sql",
    "deployment/start-identity.sh",
    "deployment/nao-realm.json",
    "deployment/gateway.conf.template",
    "deployment/recovery.py",
    "deployment/check-deployment.py",
    "deployment/README.md",
    "codespace/keycloak/theme/login/theme.properties",
    "codespace/keycloak/theme/login/resources/img/audit.svg",
    "codespace/keycloak/theme/login/resources/css/audit.css",
    "codespace/keycloak/theme/login/resources/css/language-header.css",
    "codespace/keycloak/theme/login/resources/js/workspace-locale.js",
    "codespace/keycloak/theme/login/resources/js/language-header.js",
    "codespace/keycloak/theme/login/messages/messages_en.properties",
    "codespace/keycloak/theme/login/messages/messages_fr.properties",
    "docs/audit-workflow.md",
    "docs/portfolio-management.md",
    "docs/user-guide.md",
    "docs/workflows.bpmn",
)


def sha256(path):
    fingerprint = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            fingerprint.update(block)
    return fingerprint.hexdigest()


def trusted_file(name):
    # Refuser les liens symboliques, y compris dans un répertoire parent : un remplacement du thème
    # ou d'un guide ne doit pas substituer accidentellement un fichier privé provenant d'ailleurs.
    path = ROOT / name
    if path.resolve(strict=True) != path or not path.is_file():
        raise ValueError("An allow-listed release input is not a regular file: " + name)
    return path


def docker(*args):
    # La commande inspect demande uniquement les champs nécessaires ; elle ne lit pas l'environnement de l'image.
    return subprocess.run(["docker", *args], check=True, stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL, text=True).stdout.strip()


@contextmanager
def application_jar(image_id, temp):
    container = docker("create", "--network", "none", image_id)
    try:
        path = temp / "audit.jar"
        docker("cp", container + ":/app/audit.jar", str(path))
        with zipfile.ZipFile(path) as jar:
            entries = jar.namelist()
            if ("BOOT-INF/classes/static/index.html" not in entries or
                    "BOOT-INF/classes/com/calinfo/naoaudit/assignment/RegistryPackageController.class" not in entries or
                    not any(re.fullmatch(r"BOOT-INF/classes/static/main[^/]*\.js", item) for item in entries)):
                raise ValueError("The image is missing the expected Spring and Angular release payload.")
            if jar.testzip() is not None:
                raise ValueError("The application JAR failed archive validation.")
        yield path
    finally:
        docker("container", "rm", container)


def runtime_reference():
    # Les étapes de construction compilent le projet ; seule la dernière image et son contrat
    # d'exécution doivent correspondre à la recette livrée.
    recipe = trusted_file("deployment/runtime.Dockerfile").read_text(encoding="utf8")
    runtime = re.findall(r"^FROM ([^\s]+)$", recipe, re.MULTILINE)
    source = trusted_file("Dockerfile").read_text(encoding="utf8")
    stages = re.findall(r"^FROM ([^\s]+).*?$", source, re.MULTILINE)
    if len(runtime) != 1 or not stages or runtime[0] != stages[-1]:
        raise ValueError("The packaged runtime and the source runtime base differ.")
    return runtime[0]


def add(archive, name, data, *, compressed=True):
    # Destinations fixes, dates constantes et permissions ordinaires rendent le paquet reproductible.
    meta = zipfile.ZipInfo(PREFIX + name, date_time=(1980, 1, 1, 0, 0, 0))
    meta.create_system = 3
    meta.external_attr = 0o100644 << 16
    meta.compress_type = zipfile.ZIP_DEFLATED if compressed else zipfile.ZIP_STORED
    digest = hashlib.sha256()
    with archive.open(meta, "w", force_zip64=True) as target:
        if isinstance(data, Path):
            with data.open("rb") as source:
                for block in iter(lambda: source.read(1024 * 1024), b""):
                    digest.update(block)
                    target.write(block)
        else:
            digest.update(data)
            target.write(data)
    return digest.hexdigest()


def package(image, destination):
    if destination.suffix.lower() != ".zip" or not destination.parent.is_dir():
        raise ValueError("Use a ZIP filename in an existing output directory.")
    if destination.exists():
        raise ValueError("The output file already exists. Choose a new delivery filename.")
    if image.startswith("-"):
        raise ValueError("Supply a local image name or immutable image ID.")
    fields = docker("image", "inspect", "--format",
                    "{{.Id}}|{{.Os}}/{{.Architecture}}|{{.Config.User}}|{{.Config.WorkingDir}}|{{json .Config.Entrypoint}}",
                    image).split("|")
    if len(fields) != 5 or not re.fullmatch(r"sha256:[a-f0-9]{64}", fields[0]):
        raise ValueError("Docker did not supply an unambiguous image identity.")
    image_id, platform, user, workdir, entry = fields
    if (user, workdir, json.loads(entry)) != ("10001:10001", "/app", ["java", "-jar", "/app/audit.jar"]):
        raise ValueError("The source image has a different runtime identity or entry point.")
    files = {name: trusted_file(name) for name in FILES}
    files["INSTALL.md"] = trusted_file("deployment/INSTALL.md")
    files["runtime/Dockerfile"] = trusted_file("deployment/runtime.Dockerfile")
    runtime = runtime_reference()
    with tempfile.TemporaryDirectory(prefix=".nao-release-", dir=destination.parent) as private:
        temp = Path(private)
        staged = temp / "delivery.zip"
        with application_jar(image_id, temp) as jar, zipfile.ZipFile(staged, "w") as archive:
            # Le tag peut être déplacé pendant le travail ; docker cp utilise l'ID immuable acquis au départ.
            files["runtime/audit.jar"] = jar
            info = {"format": 1, "applicationImageId": image_id, "sourcePlatform": platform,
                    "runtimeBase": runtime, "applicationJarSha256": sha256(jar)}
            files["release.json"] = (json.dumps(info, indent=2) + "\n").encode()
            sums = []
            for name in sorted(files):
                digest = add(archive, name, files[name], compressed=name != "runtime/audit.jar")
                sums.append(f"{digest}  {name}\n")
            add(archive, "SHA256SUMS", "".join(sums).encode())
        with zipfile.ZipFile(staged) as result:
            if result.testzip() is not None:
                raise ValueError("The completed ZIP failed CRC verification.")
        fingerprint = sha256(staged)
        # La destination apparaît uniquement si elle est toujours libre, même si deux commandes
        # de livraison ont choisi le même nom. Les octets sont sur le même système de fichiers.
        os.link(staged, destination)
    return fingerprint


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Package a tested local Audit Workspace image for installation.")
    parser.add_argument("--image", default="nao-audit-release:local")
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    try:
        result = package(args.image, args.output.absolute())
    except subprocess.CalledProcessError as failure:
        sys.exit(f"Release packaging failed during Docker {failure.cmd[1]} (exit {failure.returncode}).")
    except (OSError, ValueError, zipfile.BadZipFile) as failure:
        sys.exit("Release packaging failed: " + str(failure))
    print(f"{result}  {args.output.name}")
