"""Active les langues sur les anciens aperçus, dont le realm est conservé au démarrage."""
import json
import re
import secrets
import subprocess
import time
import uuid


def ensure_demo_locales(compose, runtime, state, write_private_json):
    """Le lanceur détient le verrou du Codespace. Seul son realm fictif est concerné.

    Les sondes en lecture seule sur la version PostgreSQL de Keycloak évitent un
    arrêt et tout privilège temporaire sur les aperçus déjà bilingues. Keycloak
    reste l'unique auteur des modifications via ses outils d'administration.
    """
    journal = state / "locale-upgrade.json"

    def invoke(args, environment=runtime):
        # La CLI d'administration et le bootstrap peuvent citer le client sur stderr.
        # Aucun détail de commande ou d'authentification ne sort de ce processus.
        return subprocess.run([*compose, *args], env=environment, capture_output=True, text=True)

    def query(sql):
        result = invoke(["exec", "-T", "identity-db", "psql", "-XAt", "-v", "ON_ERROR_STOP=1",
                         "-U", "nao", "-d", "nao", "-c", sql])
        if result.returncode:
            raise SystemExit("Could not check the preview identity database. Restart codespace/run.")
        return result.stdout.strip()

    def bilingual():
        flag = query("""SELECT internationalization_enabled AND
                    (SELECT count(DISTINCT value) FROM realm_supported_locales
                     WHERE realm_id=r.id AND value IN ('en','fr'))=2
                    FROM realm r WHERE r.name='nao'""")
        if flag not in ("t", "f"):
            raise SystemExit("The preview identity realm is unavailable. Restart codespace/run.")
        return flag == "t"

    if bilingual() and not journal.exists():
        return
    if not journal.exists():
        # Le fichier privé précède toute élévation. Un arrêt brutal après le bootstrap
        # laisse donc une identité précise à révoquer lors du prochain démarrage.
        write_private_json(journal, {"client": "nao-locale-" + uuid.uuid4().hex,
                                     "secret": secrets.token_urlsafe(48)})
    try:
        credentials = json.loads(journal.read_text(encoding="utf-8"))
        client = credentials["client"]
        secret = credentials["secret"]
        if not (re.fullmatch(r"nao-locale-[0-9a-f]{32}", client)
                and re.fullmatch(r"[A-Za-z0-9_-]{64}", secret)):
            raise ValueError
    except (ValueError, TypeError, KeyError):
        raise SystemExit("Invalid private language-upgrade journal. Restore its private backup.")
    environment = dict(runtime, KC_CLI_CLIENT_SECRET=secret)

    def client_id():
        # Le format aléatoire strict ci-dessus interdit tout caractère SQL.
        return query("SELECT c.id FROM client c JOIN realm r ON r.id=c.realm_id "
                     f"WHERE r.name='master' AND c.client_id='{client}'")

    def admin(args):
        # Les commandes de ressource kcadm n'ouvrent pas de session avec le seul
        # secret d'environnement. « config credentials » le prend en charge sans
        # l'exposer dans les arguments d'un processus. Le jeton n'occupe que la
        # mémoire partagée du conteneur et le répertoire privé est détruit en sortie.
        authenticated_call = """
            umask 077
            session=$(mktemp -d /dev/shm/nao-locale.XXXXXXXX) || exit 1
            trap 'status=$?; rm -rf -- "$session" || exit 1; exit "$status"' EXIT
            cli=/opt/keycloak/bin/kcadm.sh
            "$cli" config credentials --config "$session/session" --server http://localhost:8080/identity \
                --realm master --client "$1" || exit 1
            shift
            "$cli" "$@" --config "$session/session"
        """
        return invoke(["exec", "-T", "-e", "KC_CLI_CLIENT_SECRET", "keycloak",
                       "bash", "-c", authenticated_call, "kcadm", client, *args], environment)

    def realm_settings():
        # Le bootstrap exige l'arrêt du serveur. Après le redémarrage, attendre le
        # canal d'administration interne sans confondre son délai avec une erreur de droits.
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline:
            result = admin(["get", "realms/nao", "--fields", "supportedLocales,defaultLocale"])
            if result.returncode == 0:
                return json.loads(result.stdout)
            time.sleep(2)
        raise SystemExit("Preview identity administration is unavailable. Restart codespace/run.")

    try:
        if not bilingual():
            if not client_id():
                if invoke(["stop", "keycloak"]).returncode:
                    raise SystemExit("Could not stop the preview identity service for its language upgrade.")
                try:
                    bootstrap = invoke(["run", "--rm", "--no-deps", "-T", "-e", "KC_CLI_CLIENT_SECRET",
                                        "keycloak", "bootstrap-admin", "service", "--client-id", client,
                                        "--client-secret:env=KC_CLI_CLIENT_SECRET", "--log-level=error"], environment)
                finally:
                    if invoke(["start", "keycloak"]).returncode:
                        raise SystemExit("Could not restart the preview identity service. Restart codespace/run.")
                if bootstrap.returncode:
                    raise SystemExit("Could not initialize the preview language upgrade. Restart codespace/run.")
            existing = realm_settings()
            languages = sorted(set(existing.get("supportedLocales") or []) | {"en", "fr"})
            # N'envoyer que les attributs de langue, en préservant les autres langues
            # et la langue par défaut choisie par un opérateur.
            args = ["update", "realms/nao", "--no-merge", "-s", "internationalizationEnabled=true",
                    "-s", "supportedLocales=" + json.dumps(languages)]
            if not existing.get("defaultLocale"):
                args.extend(["-s", "defaultLocale=en"])
            if admin(args).returncode or not bilingual():
                raise SystemExit("The preview sign-in languages could not be enabled. Restart codespace/run.")
    finally:
        identity = client_id()
        if identity:
            if admin(["delete", "clients/" + identity]).returncode or client_id():
                raise SystemExit("Could not revoke the temporary preview administrator. "
                                 "Keep the private journal and restart codespace/run to finish revocation.")
        journal.unlink()
