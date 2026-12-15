"""Contrôle local du parcours navigateur OIDC des sept rôles fictifs.

Exécuter après codespace/run sur localhost. Les mots de passe de test et les cookies
restent en mémoire ; seules des assertions sur le sujet, les rôles et le périmètre sont rapportées.
"""
from html.parser import HTMLParser
from http.cookiejar import CookieJar, DefaultCookiePolicy
import json
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, Request, build_opener


ORIGIN = "http://localhost:8080"


class LocalBrowserPolicy(DefaultCookiePolicy):
    """Reproduit l'exception de contexte sûr des navigateurs pour la seule boucle locale de la démo."""
    def return_ok_secure(self, cookie, request):
        target = urlsplit(request.full_url)
        if target.scheme == "http" and target.hostname in ("localhost", "127.0.0.1"):
            return True
        return super().return_ok_secure(cookie, request)


class LoginForm(HTMLParser):
    """Rejoue le formulaire reçu du fournisseur avec ses champs cachés, y compris les évolutions du thème."""
    def __init__(self):
        super().__init__()
        self.action = None
        self.hidden = {}
        self.inside = False

    def handle_starttag(self, tag, attrs):
        attributes = dict(attrs)
        if tag == "form" and attributes.get("id") == "kc-form-login":
            self.inside = True
            self.action = attributes["action"]
        if self.inside and tag == "input" and attributes.get("type") == "hidden" and attributes.get("name"):
            self.hidden[attributes["name"]] = attributes.get("value", "")

    def handle_endtag(self, tag):
        if tag == "form":
            self.inside = False


def login(username, password, origin=ORIGIN):
    """Une réserve de cookies par personne empêche la réutilisation involontaire du SSO d'un autre rôle."""
    cookies = CookieJar(policy=LocalBrowserPolicy())
    browser = build_opener(HTTPCookieProcessor(cookies))
    with browser.open(origin + "/oauth2/authorization/nao", timeout=15) as response:
        page = response.read().decode()
    form = LoginForm()
    form.feed(page)
    action = urlsplit(form.action or "")
    expected = urlsplit(origin)
    if not form.action or (action.scheme, action.netloc) != (expected.scheme, expected.netloc):
        raise AssertionError("The application sign-in form did not stay on the expected origin")
    fields = dict(form.hidden, username=username, password=password)
    with browser.open(Request(form.action, data=urlencode(fields).encode()), timeout=15) as response:
        if response.geturl() != origin + "/":
            raise AssertionError(f"Sign-in did not return to the workspace for {username}")
    return browser, cookies


def run():
    accounts = json.loads((Path(__file__).parent / ".local/demo-accounts.json").read_text())
    for username, password in accounts.items():
        browser, cookies = login(username, password)
        # La même ressource identifie le compte connecté puis confirme la fin de sa session.
        current_user_url = ORIGIN + "/api/v1/users/current"
        with browser.open(current_user_url, timeout=10) as response:
            session = json.load(response)
        role = username.replace("-", "_").upper()
        assert session["username"] == username and set(session["roles"]) == {role}, username
        if role == "AUDITEE":
            assert session["organisation"] == "laguna", username
        else:
            assert session["division"] == "North", username
        csrf = next(cookie.value for cookie in cookies if cookie.name == "XSRF-TOKEN")
        with browser.open(Request(ORIGIN + "/logout", data=b"", headers={"X-XSRF-TOKEN": csrf}), timeout=10):
            pass
        try:
            with browser.open(current_user_url, timeout=10):
                raise AssertionError("The signed-out session retained access")
        except HTTPError as failure:
            assert failure.code == 401, username
        print(f"PASS {username} — sign-in, scope and sign-out")


if __name__ == "__main__":
    run()
