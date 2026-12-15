"""Recette isolée d'un ancien realm fictif sur la même image que le Codespace."""
import json
import os
from pathlib import Path
import runpy
import secrets
import subprocess
import tempfile
import time
import uuid
from unittest.mock import patch

from locale_upgrade import ensure_demo_locales


def check():
    """Une troisième langue et le compte fictif servent de témoins de conservation.

    L'UUID du projet isole tous ses conteneurs et volumes. Aucun service ne publie
    de port et les seuls secrets utilisés sont créés pour cette exécution.
    """
    here = Path(__file__).resolve().parent
    launcher = runpy.run_path(str(here / "run"))
    project = "nao-locale-test-" + uuid.uuid4().hex[:12]
    with tempfile.TemporaryDirectory() as directory:
        state = Path(directory)
        realm = json.loads((here / "keycloak/nao-realm.json").read_text())
        realm.update(internationalizationEnabled=True, defaultLocale="de", supportedLocales=["en", "de"])
        fixture = state / "nao-realm.json"
        fixture.write_text(json.dumps(realm), encoding="utf-8")
        override = state / "compose.json"
        override.write_text(json.dumps({"services": {"keycloak": {"volumes": [
            str(fixture) + ":/opt/keycloak/data/import/nao-realm.json:ro"]}}}), encoding="utf-8")
        compose = ["docker", "compose", "-p", project, "-f", str(here / "compose.yaml"), "-f", str(override)]
        runtime = dict(os.environ, NAO_PUBLIC_ORIGIN="http://localhost:8080", NAO_HOST="localhost:8080",
                       NAO_SCHEME="http", NAO_PORT="8080", NAO_COOKIE_SECURE="false")
        for name in ("AUDIT_DB_BOOTSTRAP", "AUDIT_DB_PASSWORD", "IDENTITY_DB_BOOTSTRAP",
                     "IDENTITY_DB_PASSWORD", "OIDC_SECRET",
                     *(u.upper().replace("-", "_") + "_PASSWORD" for u in launcher["ACCOUNTS"])):
            runtime["NAO_" + name] = secrets.token_urlsafe(36)

        def call(args):
            return subprocess.run([*compose, *args], env=runtime, text=True, capture_output=True)

        def read(sql):
            return call(["exec", "-T", "identity-db", "psql", "-XAt", "-U", "nao", "-d", "nao", "-c", sql])

        try:
            assert call(["up", "--detach", "--pull", "never", "keycloak"]).returncode == 0
            deadline = time.monotonic() + 140
            while time.monotonic() < deadline:
                if read("SELECT default_locale FROM realm WHERE name='nao'").stdout.strip() == "de":
                    break
                time.sleep(2)
            else:
                raise RuntimeError("Isolated identity realm was not imported.")
            count_sql = "SELECT count(*) FROM user_entity u JOIN realm r ON r.id=u.realm_id WHERE r.name='nao'"
            identities = read(count_sql).stdout.strip()
            assert int(identities) == len(launcher["ACCOUNTS"])
            # Simuler une indisponibilité entre la sauvegarde du realm et la révocation.
            # Le prochain démarrage doit reprendre grâce au journal, y compris si les
            # langues sont déjà actives. L'authentification et les autres appels sont réels.
            run_command = subprocess.run

            def interrupted_cleanup(args, **kwargs):
                if args[-2] == "delete" and args[-1].startswith("clients/"):
                    return subprocess.CompletedProcess(args, 1, "", "")
                return run_command(args, **kwargs)

            with patch("locale_upgrade.subprocess.run", side_effect=interrupted_cleanup):
                try:
                    ensure_demo_locales(compose, runtime, state, launcher["write_private_json"])
                except SystemExit as failure:
                    assert "Could not revoke" in str(failure)
                else:
                    raise AssertionError("Expected a failed revocation to stop the preview launch.")
            assert (state / "locale-upgrade.json").exists()
            ensure_demo_locales(compose, runtime, state, launcher["write_private_json"])
            assert read("SELECT default_locale FROM realm WHERE name='nao'").stdout.strip() == "de"
            assert read("SELECT value FROM realm_supported_locales l JOIN realm r ON r.id=l.realm_id "
                        "WHERE r.name='nao' ORDER BY value").stdout.splitlines() == ["de", "en", "fr"]
            assert read(count_sql).stdout.strip() == identities
            assert read("SELECT count(*) FROM client WHERE client_id LIKE 'nao-locale-%'").stdout.strip() == "0"
            assert not (state / "locale-upgrade.json").exists()
            # Un aperçu déjà migré doit pouvoir être contrôlé même si Keycloak est arrêté.
            assert call(["stop", "keycloak"]).returncode == 0
            ensure_demo_locales(compose, runtime, state, launcher["write_private_json"])
            print("PASS preview locale upgrade, previous languages, users, resumed revocation and second start")
        finally:
            if call(["down", "--volumes", "--remove-orphans"]).returncode:
                raise RuntimeError("Could not clean the disposable locale test project.")


if __name__ == "__main__":
    check()
