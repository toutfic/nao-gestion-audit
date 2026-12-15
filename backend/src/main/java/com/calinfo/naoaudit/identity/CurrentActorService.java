package com.calinfo.naoaudit.identity;

/** Fournit aux services métier l'identité authentifiée de la requête en cours. */
public interface CurrentActorService {
    AuditActor current();
}
