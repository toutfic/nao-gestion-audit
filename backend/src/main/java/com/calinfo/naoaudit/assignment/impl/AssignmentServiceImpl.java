package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.catalogue.CatalogueService;
import com.calinfo.naoaudit.common.DynamicListDto;
import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import com.calinfo.naoaudit.common.exception.ErrorException;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.CurrentActorService;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Chaque écriture conserve dans la même transaction décision, pièces, état et historique métier.
 * Les traces DEBUG expliquent le chemin suivi avant le commit. Les références, personnes, textes et
 * clés de rejeu restent dans leurs enregistrements métier et ne sont pas recopiés dans le diagnostic.
 */
@Slf4j
@Service
public class AssignmentServiceImpl implements AssignmentService {
    // Listes fermées pour les refus : une nouvelle valeur reste masquée tant qu'elle n'est pas reconnue ici.
    // Elles limitent uniquement le diagnostic ; AssignmentPolicy reste seule responsable des permissions.
    private static final Set<String> LOGGABLE_ACTIONS = Set.of("ASSIGN_TEAM", "SAVE_PLAN", "SUBMIT_PLAN",
            "APPROVE_PLAN", "RETURN_PLAN", "OPEN_REQUEST", "ANSWER_REQUEST", "COMPLETE_FIELDWORK", "CREATE_LETTER",
            "ISSUE_DOCUMENT", "SUBMIT_DOCUMENT", "APPROVE_DOCUMENT", "RETURN_DOCUMENT",
            "FILE_REGISTRY", "CLOSE", "UPLOAD_EVIDENCE", "UPLOAD_DELIVERABLE");
    private static final Set<String> LOGGABLE_STAGES = Set.of("RECEIVED", "PLANNING", "AWAITING_APPROVAL",
            "IN_PROGRESS", "REPORTING", "FILED", "CLOSED");
    private final CurrentActorService identities;
    private final AssignmentQueryService queries;
    private final CatalogueService catalogue;
    private final ReceiptSchemaServiceImpl receiptForms;
    private final AssignmentReadRepository assignments;
    private final AssignmentWriteRepository writes;
    private final DocumentWriteRepository documents;
    private final RequestWriteRepository requests;
    private final AttachmentScanner scanner;
    private final AssignmentEventWriteRepository events;

    AssignmentServiceImpl(CurrentActorService identities, AssignmentQueryService queries, CatalogueService catalogue,
            AssignmentReadRepository assignments, AssignmentWriteRepository writes, DocumentWriteRepository documents,
            RequestWriteRepository requests, AssignmentEventWriteRepository events, AttachmentScanner scanner,
            ReceiptSchemaServiceImpl receiptForms) {
        this.identities = identities;
        this.queries = queries;
        this.catalogue = catalogue;
        this.receiptForms = receiptForms;
        this.assignments = assignments;
        this.writes = writes;
        this.documents = documents;
        this.requests = requests;
        this.scanner = scanner;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DynamicListDto<AssignmentResource> list(int start, int limit, String q, String status) {
        return queries.list(identities.current(), start, limit, q, status);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AssignmentResource read(String id) {
        var actor = identities.current();
        return queries.detail(actor, queries.visible(actor, id));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AuditFile download(String id, String documentId) {
        return queries.download(identities.current(), id, documentId);
    }

    @Override
    @Transactional
    public AssignmentResource create(String organisationId, String period, MultipartFile file, String submissionKey) {
        return create(organisationId, period, file, submissionKey, null);
    }

    @Override
    @Transactional
    public AssignmentResource create(String organisationId, String period, MultipartFile file, String submissionKey, ReceiptInputDto fields) {
        var actor = identities.current();
        // Le catalogue annonce cette même capacité au formulaire ; un appel direct doit subir le même contrôle.
        if (!actor.canReceiveStatements()) {
            log.debug("Réception refusée : identité non habilitée au dépôt");
            throw denied();
        }
        boolean external = actor.isAuditee();
        if (external && !organisationId.equals(actor.organisation())) {
            log.debug("Réception refusée : organisme demandé hors du périmètre externe");
            throw AssignmentException.missing();
        }
        var portfolio = catalogue.lockPortfolio(organisationId).orElseThrow(() -> {
            log.debug("Réception refusée : organisme introuvable");
            return AssignmentException.missing();
        });
        if (!portfolio.isApproved() && submissionKey == null) {
            log.debug("Nouvelle réception refusée [portefeuilleActif=false, cléDeRejeuPrésente=false]");
            throw AssignmentException.missing();
        }
        String financialPeriod = required(period, 80);
        var source = AuditUpload.read(file);
        String digest = null;
        if (submissionKey != null) {
            if (!submissionKey.matches("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) {
                log.debug("Réception refusée : format de clé de rejeu invalide");
                throw new AssignmentException("audit.receipt.key");
            }
            submissionKey = submissionKey.toLowerCase(Locale.ROOT);
            digest = receiptDigest(financialPeriod, source);
            // Le verrou du portefeuille précède la recherche : deux répétitions simultanées voient la même réception.
            var existing = assignments.findByPortfolioIdAndReceiptActorAndReceiptKey(organisationId, actor.username(), submissionKey);
            if (existing.isPresent()) {
                // L'empreinte historique reste vérifiable. Les nouveaux champs sont comparés à l'instantané original.
                if (!digest.equals(existing.get().getReceiptDigest()) || !receiptForms.matches(existing.get().getReceiptSnapshot(), fields)) {
                    log.debug("Réception en conflit : clé déjà utilisée avec un dépôt différent");
                    throw new AssignmentException("audit.receipt.changed");
                }
                log.debug("Réception rejouée : retour de la mission existante après vérification du dépôt");
                return queries.detail(actor, existing.get());
            }
        }
        // Une réception déjà confirmée peut être relue après désactivation. Seule une nouvelle mission est interdite.
        if (!portfolio.isApproved()) {
            log.debug("Nouvelle réception refusée [portefeuilleActif=false, dépôtAntérieur=false]");
            throw AssignmentException.missing();
        }
        // Un rejeu identique renvoie la mission existante ; seuls les nouveaux dépôts autorisés sont analysés.
        String receiptSnapshot = receiptForms.capture(fields);
        scanner.check(source.content());
        log.debug("Réception orientée vers une nouvelle mission [externe={}, cléDeRejeuPrésente={}, étatDemandé=RECEIVED]",
                external, submissionKey != null);
        Instant now = writes.transactionTime();
        var newMission = new AssignmentEntity();
        newMission.setId(newId());
        int year = Year.now(ZoneId.of("Indian/Mauritius")).getValue();
        newMission.setReference("NAO-%d-%04d".formatted(year, writes.nextReference()));
        newMission.setPortfolio(portfolio);
        // Le portefeuille est modifiable depuis l'annuaire. Sceller son libellé sous le même verrou que le routage.
        newMission.setOrganisationName(portfolio.getName());
        newMission.setDivision(portfolio.getDivision());
        newMission.setDivisionHead(portfolio.getDivisionHead());
        newMission.setMinistry(portfolio.isMinistry());
        newMission.setReferenceRequired(portfolio.isReferenceRequired());
        newMission.setReviewRequired(portfolio.isReviewRequired());
        newMission.setPeriod(financialPeriod);
        newMission.setReceiptActor(actor.username());
        newMission.setReceiptKey(submissionKey);
        newMission.setReceiptDigest(digest);
        newMission.setReceiptSnapshot(receiptSnapshot);
        newMission.setStatus("RECEIVED");
        newMission.setUpdatedAt(now);
        var mission = writes.save(newMission);
        addDocument(mission, "FINANCIAL_STATEMENT", "UPLOADED", null, source, actor, now);
        event(mission, "RECEIVE_STATEMENTS", actor, source.name(), now);
        event(mission, "ROUTE_DIVISION", actor, portfolio.getDivision() + " / " + portfolio.getDivisionHead(), now);
        return queries.detail(actor, mission);
    }

    @Override
    @Transactional
    public AssignmentResource act(String id, ActionDto command) {
        var actor = identities.current();
        var mission = lock(actor, id);
        var current = queries.detail(actor, mission);
        String action = required(command.getAction(), 40);
        if (!current.getActions().contains(action)) {
            if (log.isDebugEnabled()) {
                String stage = current.getStatus();
                log.debug("Commande de mission refusée [action={}, étatInitial={}, nombreAutorisé={}]",
                        LOGGABLE_ACTIONS.contains(action) ? action : "NON_RECONNU",
                        stage != null && LOGGABLE_STAGES.contains(stage) ? stage : "NON_RECONNU", current.getActions().size());
            }
            throw denied();
        }
        // Seule une commande issue du vocabulaire fermé d'AssignmentPolicy peut atteindre ce diagnostic.
        log.debug("Commande de mission autorisée [action={}, étatInitial={}]", action, current.getStatus());
        Instant now = writes.transactionTime();
        String detail = null;
        switch (action) {
            case "ASSIGN_TEAM" -> detail = assignTeam(mission, command.getPersonIds(), actor);
            case "SAVE_PLAN" -> {
                detail = required(command.getText(), 16000);
                mission.setPlan(detail);
            }
            case "SUBMIT_PLAN" -> {
                mission.setSubmittedBy(actor.username());
                mission.setStatus("AWAITING_APPROVAL");
            }
            case "APPROVE_PLAN" -> mission.setStatus("IN_PROGRESS");
            case "RETURN_PLAN" -> {
                detail = required(command.getText(), 400);
                mission.setStatus("PLANNING");
            }
            case "OPEN_REQUEST" -> {
                var request = new RequestEntity();
                request.setId(newId());
                request.setAssignment(mission);
                request.setQuestion(required(command.getText(), 4000));
                request.setCreatedAt(now);
                requests.save(request);
                detail = request.getId();
            }
            case "ANSWER_REQUEST" -> {
                String requestId = required(command.getRequestId(), 48);
                var request = requests.findByAssignmentIdAndIdAndAnsweredAtIsNull(id, requestId)
                        .orElseThrow(() -> {
                            log.debug("Réponse refusée : aucune demande ouverte correspondante dans la mission");
                            return new AssignmentException("audit.request.unavailable");
                        });
                request.setAnswer(required(command.getText(), 8000));
                request.setAnsweredAt(now);
                detail = requestId;
            }
            case "COMPLETE_FIELDWORK" -> mission.setStatus("REPORTING");
            case "CREATE_LETTER" -> {
                String letter = required(command.getText(), 16000);
                var file = new AuditFile("Management-letter-" + mission.getReference() + ".txt", letter.getBytes(StandardCharsets.UTF_8));
                detail = addDocument(mission, "MANAGEMENT_LETTER", "DRAFT", null, file, actor, now);
            }
            case "ISSUE_DOCUMENT", "SUBMIT_DOCUMENT", "APPROVE_DOCUMENT", "RETURN_DOCUMENT" -> {
                var document = authorisedDocument(current, required(command.getDocumentId(), 48), action);
                // La pièce identifiée possède son propre visa. Le droit obtenu sur une autre pièce du même dossier
                // ne permet jamais d'émettre, d'approuver ou de retourner cette version.
                detail = document.getId();
                if ("SUBMIT_DOCUMENT".equals(action)) {
                    requireTransition(documents.submitForReview(id, document.getId(), actor.username()));
                } else {
                    String state = switch (action) {
                        case "ISSUE_DOCUMENT" -> "ISSUED";
                        case "APPROVE_DOCUMENT" -> "ACCEPTED";
                        default -> "NEEDS_REVISION";
                    };
                    if ("RETURN_DOCUMENT".equals(action)) detail += " · " + required(command.getText(), 400);
                    requireTransition(documents.changeState(id, document.getId(), document.getState(), state));
                }
            }
            case "FILE_REGISTRY" -> {
                // La référence de classement désigne l'ensemble du dossier scellé, versions antérieures incluses.
                detail = "REG-" + mission.getReference();
                mission.setRegistryReference(detail);
                mission.setStatus("FILED");
            }
            case "CLOSE" -> mission.setStatus("CLOSED");
            default -> {
                log.debug("Commande de mission refusée : opération non traitée par le circuit des actions");
                throw new AssignmentException("audit.action.invalid");
            }
        }
        log.debug("Commande de mission appliquée dans la transaction [action={}, étatInitial={}, étatObtenu={}]",
                action, current.getStatus(), mission.getStatus());
        event(mission, action, actor, detail, now);
        // OperationForm.completed transmet cette fiche à AssignmentView : état, pièces et actions proviennent de la même transition.
        return queries.detail(actor, mission);
    }

    @Override
    @Transactional
    public AssignmentResource upload(String id, String kind, String requestId, String documentId, MultipartFile input) {
        var actor = identities.current();
        var mission = lock(actor, id);
        var current = queries.detail(actor, mission);
        boolean external = actor.isAuditee();
        if ("EVIDENCE".equals(kind)) {
            boolean permitted = current.getActions().contains("UPLOAD_EVIDENCE");
            if (!permitted || documentId != null || (external && requestId == null)) {
                log.debug("Dépôt de preuve refusé [actionAutorisée={}, externe={}, demandePrésente={}, remplacementDemandé={}]",
                        permitted, external, requestId != null, documentId != null);
                throw denied();
            }
            if (requestId != null && current.getRequests().stream().noneMatch(r -> r.getId().equals(requestId)
                    && (!external || "OPEN".equals(r.getStatus())))) {
                log.debug("Dépôt de preuve refusé : demande inaccessible [demandeOuverteRequise={}]", external);
                throw AssignmentException.missing();
            }
        } else {
            if (!AssignmentPolicy.isDeliverable(kind)) {
                log.debug("Dépôt de pièce refusé : type de livrable inconnu");
                throw denied();
            }
            boolean permitted = current.getActions().contains("UPLOAD_DELIVERABLE");
            if (!permitted || requestId != null) {
                log.debug("Dépôt de livrable refusé [actionAutorisée={}, demandePrésente={}]", permitted, requestId != null);
                throw denied();
            }
            if ("MINISTRY_REFERENCE".equals(kind) && !mission.isMinistry()) {
                log.debug("Dépôt de feuille de référence refusé : la mission ne concerne pas un ministère");
                throw denied();
            }
            if (documentId != null) {
                var prior = authorisedDocument(current, documentId, "UPLOAD_DELIVERABLE");
                if (!kind.equals(prior.getKind())) throw new AssignmentException("audit.document.unavailable");
                requireTransition(documents.changeState(id, documentId, prior.getState(), "SUPERSEDED"));
            }
        }
        Instant now = writes.transactionTime();
        var source = AuditUpload.read(input);
        // Un échec annule également le remplacement du brouillon précédent dans cette transaction.
        scanner.check(source.content());
        var key = addDocument(mission, kind, "UPLOADED", requestId, source, actor, now);
        log.debug("Pièce ajoutée dans la transaction [type={}, externe={}, liéeÀUneDemande={}, remplacement={}]",
                kind, external, requestId != null, documentId != null);
        event(mission, "EVIDENCE".equals(kind) ? "UPLOAD_EVIDENCE" : "UPLOAD_DELIVERABLE", actor,
                documentId == null ? key : documentId + " -> " + key, now);
        return queries.detail(actor, mission);
    }

    private AssignmentEntity lock(AuditActor actor, String id) {
        var scope = AssignmentScope.of(actor);
        if (scope.external()) {
            if (scope.organisation() == null) {
                log.debug("Verrou de mission ignoré : aucun organisme associé au rôle externe");
                throw AssignmentException.missing();
            }
            return lockResult("organisme", writes.findByIdAndPortfolioId(id, scope.organisation()))
                    .orElseThrow(AssignmentException::missing);
        }
        if (scope.unrestricted()) return lockResult("registre", writes.findById(id)).orElseThrow(AssignmentException::missing);

        // Chaque recherche acquiert le verrou uniquement si l'affectation est réelle. Pour un cumul,
        // le premier rôle correspondant suffit ; la décision métier est ensuite revérifiée sous ce verrou.
        Optional<AssignmentEntity> mission = Optional.empty();
        if (scope.head() && scope.division() != null) {
            mission = lockResult("division", writes.findByIdAndDivisionHeadAndDivision(id, scope.username(), scope.division()));
        }
        if (mission.isEmpty() && scope.lead()) mission = lockResult("équipe", writes.findByIdAndTeamLeader(id, scope.username()));
        if (mission.isEmpty() && scope.auditor()) mission = lockResult("auditeur", writes.findByIdAndAuditorsContaining(id, scope.username()));
        return mission.orElseThrow(() -> {
            log.debug("Verrou de mission refusé : aucune affectation compatible [chefDivision={}, divisionPrésente={}, chefÉquipe={}, auditeur={}]",
                    scope.head(), scope.division() != null, scope.lead(), scope.auditor());
            return AssignmentException.missing();
        });
    }

    /** La présence du résultat constate le verrou effectivement obtenu sans relire la mission. */
    private static Optional<AssignmentEntity> lockResult(String scope, Optional<AssignmentEntity> mission) {
        log.debug("Recherche de verrou de mission [périmètre={}, verrouObtenu={}]", scope, mission.isPresent());
        return mission;
    }

    private static AssignmentResource.DocumentDto authorisedDocument(AssignmentResource current, String id, String action) {
        return current.getDocuments().stream().filter(d -> id.equals(d.getId()) && d.getActions().contains(action))
                .findFirst().orElseThrow(() -> new AssignmentException("audit.document.unavailable"));
    }

    private static void requireTransition(int updated) {
        log.debug("Transition documentaire sous verrou [lignesModifiées={}]", updated);
        if (updated != 1) {
            throw new AssignmentException("audit.document.unavailable");
        }
    }

    /** OperationForm.submit() envoie le chef en tête de personIds, puis les auditeurs, via le client
     * Angular AssignmentService.apply(). Cet ordre distingue les responsabilités dans ASSIGN_TEAM. */
    private String assignTeam(AssignmentEntity mission, List<String> users, AuditActor actor) {
        if (users == null || users.size() < 2 || users.size() > 30) {
            log.debug("Affectation refusée : effectif hors limites [membres={}, minimum=2, maximum=30]",
                    users == null ? 0 : users.size());
            throw new AssignmentException("audit.team.invalid");
        }
        if (users.stream().anyMatch(u -> u == null || u.isBlank() || u.length() > 120)
                || new HashSet<>(users).size() != users.size()) {
            log.debug("Affectation refusée : membre invalide ou en double [membres={}]", users.size());
            throw new AssignmentException("audit.team.invalid");
        }
        Map<String, Set<String>> eligible = new HashMap<>();
        // L'annuaire d'OperationForm peut dater. Revérifier la fonction et la division courantes sous le verrou de mission.
        for (var p : catalogue.eligiblePeople(actor)) {
            if (mission.getDivision().equals(p.getDivision())) {
                eligible.computeIfAbsent(p.getId(), ignored -> new HashSet<>()).add(p.getRole());
            }
        }
        // Trier ActionDto.personIds après OperationForm.submit() pourrait remplacer le chef choisi par un auditeur.
        String leader = users.getFirst();
        for (String user : users) {
            String role = user.equals(leader) ? "TEAM_LEADER" : "AUDITOR";
            if (!eligible.getOrDefault(user, Set.of()).contains(role)) {
                log.debug("Affectation refusée : aucun profil éligible pour le rôle dans la division [rôleRequis={}]", role);
                throw new AssignmentException("audit.team.invalid");
            }
        }
        mission.setTeamLeader(leader);
        mission.setStatus("PLANNING");
        mission.getAuditors().clear();
        mission.getAuditors().addAll(users.subList(1, users.size()));
        log.debug("Affectation appliquée dans la transaction [chefÉquipe=1, auditeurs={}]", users.size() - 1);
        return String.join(", ", users);
    }

    private String addDocument(AssignmentEntity mission, String kind, String state, String requestId, AuditFile file,
            AuditActor actor, Instant now) {
        var document = new DocumentEntity();
        document.setId(newId());
        document.setAssignment(mission);
        document.setKind(kind);
        document.setState(state);
        document.setRequestId(requestId);
        document.setName(file.name());
        document.setContent(file.content());
        document.setExternalOrigin(actor.isAuditee());
        document.setCreatedBy(actor.username());
        document.setCreatedAt(now);
        return documents.save(document).getId();
    }

    private void event(AssignmentEntity mission, String action, AuditActor actor, String detail, Instant now) {
        var event = new AssignmentEventEntity();
        event.setAssignment(mission);
        event.setAction(action);
        event.setActor(actor.username());
        event.setDetail(detail);
        event.setAt(now);
        mission.setUpdatedAt(event.getAt());
        events.save(event);
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    /** Lie l'exercice, le nom et les octets sans ambiguïté entre les champs lors d'une reprise réseau. */
    private static String receiptDigest(String period, AuditFile file) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            for (String field : List.of(period, file.name())) {
                byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                hash.update(bytes);
            }
            return HexFormat.of().formatHex(hash.digest(file.content()));
        } catch (NoSuchAlgorithmException ex) {
            throw new ErrorException("La plateforme Java doit fournir SHA-256.", ex);
        }
    }

    private static String required(String text, int max) {
        if (text == null || text.isBlank() || text.length() > max) {
            log.debug("Saisie obligatoire refusée [valeurPrésente={}, longueur={}, maximum={}]",
                    text != null, text == null ? 0 : text.length(), max);
            throw new AssignmentException("audit.input.invalid");
        }
        return text.strip();
    }

    private static ApplicationSecurityException denied() {
        return new ApplicationSecurityException("audit.action.forbidden");
    }
}
