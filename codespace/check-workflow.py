"""Recette locale sur la pile complète. Une exécution crée et conserve une mission fictive close.

Les comptes rendus d'approbation et les pièces passent par le proxy et les véritables
sessions Keycloak des rôles d'essai. Les identifiants et cookies ne sont jamais affichés.
"""
from datetime import datetime, timezone
import json
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request
from uuid import uuid4

from smoke import ORIGIN, login


class Session:
    """Envoie le jeton CSRF renouvelé par le serveur avec les mutations de cette seule identité."""
    def __init__(self, username, password, origin=ORIGIN):
        self.origin = origin
        self.browser, self.cookies = login(username, password, origin)
        self.call("/users/current")

    def call(self, path, method="GET", body=None, content=None, protect=True, raw=False, extra=None):
        headers = {}
        if extra:
            headers.update(extra)
        if content:
            headers["Content-Type"] = content
        if method != "GET" and protect:
            headers["X-XSRF-TOKEN"] = next(c.value for c in self.cookies if c.name == "XSRF-TOKEN")
        req = Request(self.origin + "/api/v1" + path, data=body, headers=headers, method=method)
        with self.browser.open(req, timeout=15) as response:
            return response.read() if raw else json.load(response)

    def act(self, path, action, **params):
        return self.call(path + "/actions", "POST", json.dumps(dict(action=action, **params)).encode(), "application/json")

    def upload(self, path, filename, submission_key=None, **fields):
        boundary = "nao-" + uuid4().hex
        parts = []
        for name, value in fields.items():
            # Les réponses aux champs personnalisés utilisent une partie JSON, comme FormData dans Angular.
            media = "\r\nContent-Type: application/json" if isinstance(value, dict) else ""
            contents = json.dumps(value) if isinstance(value, dict) else value
            parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"{media}\r\n\r\n{contents}\r\n')
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
                     f'Content-Type: text/plain\r\n\r\nFictional trial document.\r\n--{boundary}--\r\n')
        return self.call(path, "POST", "".join(parts).encode(), f"multipart/form-data; boundary={boundary}",
                         extra={"Idempotency-Key": submission_key} if submission_key else {})


def expect_status(code, operation):
    try:
        operation()
    except HTTPError as error:
        if error.code != code:
            raise AssertionError(f"Expected HTTP {code}, received {error.code}") from None
        return
    raise AssertionError(f"Expected HTTP {code}")


def run(accounts=None, origin=ORIGIN):
    # L'exercice isolé fournit ses propres identités éphémères ; le parcours manuel conserve le port habituel.
    if accounts is None:
        accounts = json.loads((Path(__file__).parent / ".local/demo-accounts.json").read_text())
    users = {name: Session(name, password, origin) for name, password in accounts.items()}
    delegate, head, lead = users["auditee"], users["division-head"], users["team-leader"]
    auditor, committee, registry, admin = (users[n] for n in ("auditor", "committee", "registry", "admin"))
    assert admin.call("/users")["count"] >= 7
    expect_status(403, lambda: delegate.call("/users"))
    # Le catalogue courant du déposant doit proposer son propre organisme pour la réception.
    catalogue = delegate.call("/catalogues/current")
    assert [org["id"] for org in catalogue["organisations"]] == ["laguna"]
    key = str(uuid4())
    receipt = {"organisation-id": "laguna", "period": "Acceptance trial " + datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%MZ")}
    case = delegate.upload("/assignments", "trial-statement.txt", key, **receipt)
    # Même dépôt après une réponse réseau perdue : ni seconde mission ni seconde pièce.
    retry = delegate.upload("/assignments", "trial-statement.txt", key, **receipt)
    assert retry["id"] == case["id"] and len(retry["documents"]) == 1
    path = "/assignments/" + case["id"]
    assert case["status"] == "RECEIVED"
    assert head.call(path)["divisionHead"] == "division-head"
    expect_status(403, lambda: head.call(path + "/actions", "POST", b'{}', "application/json", protect=False))
    head.act(path, "ASSIGN_TEAM", personIds=["team-leader", "auditor"])
    lead.act(path, "SAVE_PLAN", text="Check the trial reconciliation against the signed statements.")
    lead.act(path, "SUBMIT_PLAN")
    committee.act(path, "RETURN_PLAN", text="Identify the evidence source.")
    lead.act(path, "SAVE_PLAN", text="Check the signed trial reconciliation and the original account file.")
    lead.act(path, "SUBMIT_PLAN")
    committee.act(path, "APPROVE_PLAN")
    assert not delegate.call(path).get("plan")
    mission = auditor.act(path, "OPEN_REQUEST", text="Provide the trial reconciliation.")
    request = mission["requests"][0]["id"]
    # Le formulaire multipart et la commande JSON utilisent chacun les noms de leur contrat HTTP.
    evidence_fields = {"kind": "EVIDENCE", "request-id": request}
    internal = auditor.upload(path + "/documents", "internal-note.txt", **evidence_fields)
    internal_id = next(d["id"] for d in internal["documents"] if d["name"] == "internal-note.txt")
    document_path = f"{path}/documents/{internal_id}"
    assert auditor.call(document_path, raw=True) == b"Fictional trial document."
    expect_status(404, lambda: delegate.call(document_path, raw=True))
    delegate.upload(path + "/documents", "trial-evidence.txt", **evidence_fields)
    delegate.act(path, "ANSWER_REQUEST", text="Attached reconciliation supplied for the trial.", requestId=request)
    lead.act(path, "COMPLETE_FIELDWORK")
    result = lead.act(path, "CREATE_LETTER", text="Trial finding and proposed response.")
    draft = next(d["id"] for d in result["documents"] if d["state"] == "DRAFT")
    lead.upload(path + "/documents", "reviewed-letter.txt", kind="MANAGEMENT_LETTER", **{"document-id": draft})
    result = lead.upload(path + "/documents", "trial-report.txt", kind="AUDIT_REPORT")
    for document in result["documents"]:
        if document["kind"] in ("MANAGEMENT_LETTER", "AUDIT_REPORT") and document["state"] == "UPLOADED":
            lead.act(path, "ISSUE_DOCUMENT", documentId=document["id"])
    assert registry.act(path, "FILE_REGISTRY")["registryReference"]
    final = registry.act(path, "CLOSE")
    assert final["status"] == "CLOSED" and not final["actions"]
    assert all(event["actor"] and event["at"] for event in final["history"])
    print("PASS", final["reference"], "— receipt, approval, evidence, issue, filing and closure across seven roles")
    return users, path


if __name__ == "__main__":
    run()
