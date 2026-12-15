package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.Dto;
import com.calinfo.naoaudit.common.Resource;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;

/**
 * Mission telle que l'acteur peut la consulter. AssignmentList lit les champs de synthèse de la
 * liste paginée. AssignmentView consomme la fiche détaillée, y compris celle que lui transmet
 * OperationForm.completed après une écriture.
 */
@Getter @Setter
public class AssignmentResource implements Resource<String> {
    private String id, reference, organisationId, organisation, division, divisionHead, period, status, teamLeader;
    private boolean ministry;
    private boolean referenceRequired;
    /** Règle de visa figée à la réception : son changement ultérieur au catalogue ne modifie pas le dossier. */
    private boolean reviewRequired;
    private List<String> auditors = List.of();
    private Instant updatedAt;
    private String plan, registryReference;
    /** Capacité de lecture pour le lien de versement, indépendante des commandes qui modifient une mission. */
    private boolean registryPackageAvailable;
    /** Champs visibles tels qu'ils ont été présentés au dépôt ; absents du registre paginé et des missions antérieures. */
    private ReceiptSchemaDto receiptFields;
    private List<RequestDto> requests = List.of();
    private List<DocumentDto> documents = List.of();
    private List<EventDto> history = List.of();
    /** Commandes affichables par AssignmentView pour cet état. {@link AssignmentService#act} revérifie les droits sous verrou. */
    private List<String> actions = List.of();

    /** Échange rattaché à la mission et à son organisme. */
    @Getter @Setter @AllArgsConstructor
    public static class RequestDto implements Dto {
        private String id, question, answer, status;
        private Instant createdAt, answeredAt;
    }

    /** Les octets transitent uniquement par le téléchargement après autorisation. */
    @Getter @Setter @AllArgsConstructor
    public static class DocumentDto implements Dto {
        private String id, name, kind, requestId, state;
        private Instant createdAt;
        /** Les noms ayant servi à calculer l'indépendance restent internes. Le navigateur reçoit uniquement les actions permises. */
        @com.fasterxml.jackson.annotation.JsonIgnore private boolean independentReviewer;
        private List<String> actions;
    }

    /** Date UTC, identité authentifiée et contexte de la décision au moment de l'écriture. */
    @Getter @Setter @AllArgsConstructor
    public static class EventDto implements Dto {
        private String action, actor;
        private Instant at;
        private String detail;
    }
}
