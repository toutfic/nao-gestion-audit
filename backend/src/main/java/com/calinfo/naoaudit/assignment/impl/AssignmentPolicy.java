package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentResource;
import com.calinfo.naoaudit.identity.AuditActor;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

/**
 * Source commune des actions affichées et des autorisations recontrôlées sous verrou avant mutation.
 * La trace de décision expose les capacités calculées pour cette mission. Les noms de personnes,
 * le plan et les pièces ne sont jamais nécessaires pour expliquer ces capacités.
 */
@Slf4j
final class AssignmentPolicy {
    private AssignmentPolicy() { }

    /** Règle de lecture commune au lien de la fiche et au contrôle de RegistryPackageServiceImpl.prepare. */
    static boolean registryPackageReader(AuditActor actor) {
        // Comme AssignmentScope, la qualité d'organisme externe prime sur tout cumul de rôles.
        return !actor.isAuditee() && (actor.roles().contains("REGISTRY") || actor.roles().contains("ADMIN"));
    }

    /** Même une mission historique déclarée classée doit porter sa référence de versement. */
    static boolean isFiled(String status, String reference) {
        return ("FILED".equals(status) || "CLOSED".equals(status)) && reference != null && !reference.isBlank();
    }

    static List<String> actions(AuditActor actor, AssignmentResource mission, String submittedBy) {
        Set<String> allowed = new LinkedHashSet<>();
        boolean external = actor.isAuditee();
        boolean lead = !external && actor.roles().contains("TEAM_LEADER") && actor.username().equals(mission.getTeamLeader());
        boolean team = lead || (!external && actor.roles().contains("AUDITOR") && mission.getAuditors().contains(actor.username()));
        boolean head = !external && actor.roles().contains("DIVISION_HEAD")
                && actor.username().equals(mission.getDivisionHead()) && mission.getDivision().equals(actor.division());
        boolean registry = !external && actor.roles().contains("REGISTRY");
        boolean open = mission.getRequests().stream().anyMatch(r -> "OPEN".equals(r.getStatus()));
        String stage = mission.getStatus();
        switch (stage) {
            case "RECEIVED" -> {
                if (head) allowed.add("ASSIGN_TEAM");
            }
            case "PLANNING" -> {
                if (head) allowed.add("ASSIGN_TEAM");
                if (team || head) allowed.add("SAVE_PLAN");
                if (lead || head) {
                    boolean hasPlan = mission.getPlan() != null && !mission.getPlan().isBlank();
                    if (hasPlan) allowed.add("SUBMIT_PLAN");
                    log.debug("Éligibilité à la soumission du plan [planRenseigné={}]", hasPlan);
                }
            }
            case "AWAITING_APPROVAL" -> {
                // Un compte cumulant plusieurs fonctions ne valide pas le plan qu'il a soumis.
                boolean committee = !external && actor.roles().contains("COMMITTEE");
                boolean independentReviewer = committee && !actor.username().equals(submittedBy);
                if (independentReviewer) {
                    allowed.add("APPROVE_PLAN");
                    allowed.add("RETURN_PLAN");
                }
                log.debug("Examen du plan [comitéInterne={}, réviseurIndépendant={}]", committee, independentReviewer);
            }
            case "IN_PROGRESS" -> {
                if (team) {
                    allowed.add("OPEN_REQUEST");
                    allowed.add("UPLOAD_EVIDENCE");
                }
                if (external && open) {
                    allowed.add("ANSWER_REQUEST");
                    allowed.add("UPLOAD_EVIDENCE");
                }
                if ((lead || head) && !open) allowed.add("COMPLETE_FIELDWORK");
            }
            case "REPORTING" -> {
                if (head || team) {
                    allowed.add("CREATE_LETTER");
                    allowed.add("UPLOAD_DELIVERABLE");
                }
                for (var document : mission.getDocuments()) {
                    if (!isDeliverable(document.getKind())) continue;
                    // La fiche peut comporter simultanément une lettre acceptée et un rapport à revoir.
                    // Chaque pièce reçoit ses propres commandes, vérifiées par AssignmentServiceImpl.act.
                    var perDocument = documentActions(document, mission.isReviewRequired(), head || team, head || lead,
                            !external && actor.roles().contains("COMMITTEE"));
                    document.setActions(perDocument);
                    allowed.addAll(perDocument);
                }
                if (registry && readyToFile(mission)) allowed.add("FILE_REGISTRY");
            }
            case "FILED" -> { if (registry) allowed.add("CLOSE"); }
            case "CLOSED" -> { /* La mission reste consultable après sa clôture. */ }
            default -> stage = "NON_RECONNU";
        }
        // Les valeurs d'allowed sont exclusivement les commandes constantes ajoutées ci-dessus.
        log.debug("Actions de mission [état={}, externe={}, chefDivisionAffecté={}, chefÉquipeAffecté={}, "
                        + "membreÉquipe={}, registre={}, demandeOuverte={}, actionsPermises={}]",
                stage, external, head, lead, team, registry, open, allowed);
        return List.copyOf(allowed);
    }

    static boolean isDeliverable(String kind) {
        return Set.of("MANAGEMENT_LETTER","AUDIT_REPORT","MINISTRY_REFERENCE").contains(kind);
    }

    /** Une version soumise peut être remplacée ; le nouveau fichier possède une nouvelle identité et perd tout visa. */
    private static List<String> documentActions(AssignmentResource.DocumentDto document, boolean reviewRequired,
                                                 boolean preparer, boolean issuer, boolean committee) {
        Set<String> actions = new LinkedHashSet<>();
        String state = document.getState();
        boolean fresh = Set.of("DRAFT", "UPLOADED").contains(state);
        if (preparer && (fresh || Set.of("IN_REVIEW", "ACCEPTED", "NEEDS_REVISION").contains(state)))
            actions.add("UPLOAD_DELIVERABLE");
        if (issuer && (reviewRequired ? "ACCEPTED".equals(state) : fresh)) actions.add("ISSUE_DOCUMENT");
        if (reviewRequired && issuer && fresh) actions.add("SUBMIT_DOCUMENT");
        if (reviewRequired && committee && document.isIndependentReviewer() && "IN_REVIEW".equals(state)) {
            actions.add("APPROVE_DOCUMENT");
            actions.add("RETURN_DOCUMENT");
        }
        log.debug("Décision de livrable [revueRequise={}, préparateur={}, émetteur={}, comité={}, indépendant={}, actions={}]",
                reviewRequired, preparer, issuer, committee, document.isIndependentReviewer(), actions);
        return List.copyOf(actions);
    }

    /** Le portefeuille précise les ministères pour lesquels la feuille est exigible. Tout livrable effectivement ouvert doit être émis. */
    private static boolean readyToFile(AssignmentResource mission) {
        var required = new java.util.HashSet<>(Set.of("MANAGEMENT_LETTER","AUDIT_REPORT"));
        if (mission.isReferenceRequired()) required.add("MINISTRY_REFERENCE");
        for (var document : mission.getDocuments()) {
            if (isDeliverable(document.getKind()) && !"SUPERSEDED".equals(document.getState())) {
                if (!"ISSUED".equals(document.getState())) {
                    log.debug("Classement différé [motif=LIVRABLE_NON_EMIS, référenceRequise={}]", mission.isReferenceRequired());
                    return false;
                }
                required.remove(document.getKind());
            }
        }
        boolean ready = required.isEmpty();
        log.debug("Éligibilité au classement [référenceRequise={}, typesManquants={}, classementPermis={}]",
                mission.isReferenceRequired(), required.size(), ready);
        return ready;
    }
}
