package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.assignment.ReceiptSchemaDto.FieldDto;
import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import com.calinfo.naoaudit.identity.AuditActor;
import com.calinfo.naoaudit.identity.CurrentActorService;
import java.time.Instant;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Valide les paramètres publiés et fige les champs applicables dans la transaction de réception. */
@Slf4j @Service
class ReceiptSchemaServiceImpl implements ReceiptSchemaService {
    private final CurrentActorService identities;
    private final ReceiptSchemaReadRepository schemas;
    private final ReceiptSchemaWriteRepository publications;

    ReceiptSchemaServiceImpl(CurrentActorService identities, ReceiptSchemaReadRepository schemas, ReceiptSchemaWriteRepository publications) {
        this.identities = identities;
        this.schemas = schemas;
        this.publications = publications;
    }

    private boolean admin(AuditActor actor) { return !actor.isAuditee() && actor.roles().contains("ADMIN"); }

    private ReceiptSchemaDto current() {
        var latest = schemas.findFirstByOrderByRevisionDesc().orElseThrow();
        return ReceiptSchemaCodec.read(latest.getDefinition());
    }

    @Override @Transactional(readOnly = true)
    public ReceiptSchemaDto read() {
        var actor = identities.current();
        boolean manage = admin(actor);
        log.debug("Lecture du formulaire de réception [administration={}, dépôtAutorisé={}]", manage, actor.canReceiveStatements());
        if (!manage && !actor.canReceiveStatements()) throw new ApplicationSecurityException("audit.action.forbidden");
        var schema = current();
        // L'administrateur peut réactiver un champ archivé ; le déposant ne reçoit que le formulaire applicable.
        if (!manage) schema.setFields(schema.getFields().stream().filter(f -> !f.isArchived()).toList());
        return schema;
    }

    @Override @Transactional
    public ReceiptSchemaDto update(ReceiptSchemaDto input) {
        var actor = identities.current();
        if (!admin(actor)) {
            log.debug("Publication du formulaire refusée [administrateurInterne=false]");
            throw new ApplicationSecurityException("identity.admin.required");
        }
        // Verrouiller le même enregistrement pour toutes les versions évite deux publications ayant la même base.
        publications.findByRevision(0).orElseThrow();
        var previous = current();
        if (!Objects.equals(previous.getRevision(), input.getRevision())) throw stale();
        var fields = input.getFields();
        if (fields == null || fields.size() > 100) throw invalid();
        Set<String> keys = new HashSet<>();
        for (var field : fields) {
            if (field == null || field.getKey() == null || !field.getKey().matches("[a-z][a-z0-9-]{0,39}")
                    || !keys.add(field.getKey()) || !validText(field.getLabel(), 120)
                    || !("TEXT".equals(field.getType()) || "CHOICE".equals(field.getType()))) throw invalid();
            var choices = field.getChoices() == null ? List.<String>of() : field.getChoices();
            if ("CHOICE".equals(field.getType())) {
                if (choices.isEmpty() || choices.size() > 30 || choices.stream().anyMatch(c -> !validText(c, 100))) throw invalid();
                choices = choices.stream().map(String::strip).toList();
                if (new HashSet<>(choices).size() != choices.size()) throw invalid();
            } else if (!choices.isEmpty()) throw invalid();
            field.setLabel(field.getLabel().strip());
            field.setChoices(choices);
            field.setValue(null);
        }
        // Obliger à archiver un champ publié conserve son identité, même s'il n'a encore reçu aucune réponse.
        if (previous.getFields().stream().anyMatch(f -> !keys.contains(f.getKey()))) throw invalid();
        input.setRevision(previous.getRevision() + 1);
        var publication = new ReceiptSchemaEntity();
        publication.setRevision(input.getRevision());
        publication.setDefinition(ReceiptSchemaCodec.write(input));
        publication.setPublishedAt(Instant.now());
        publication.setPublishedBy(actor.username());
        publications.save(publication);
        log.debug("Publication du formulaire [révision={}, champs={}]", input.getRevision(), fields.size());
        return input;
    }

    /** AssignmentServiceImpl.create appelle cette méthode seulement pour un nouveau dépôt, après vérification du rejeu. */
    String capture(ReceiptInputDto input) {
        var schema = current();
        if (input != null && !Objects.equals(schema.getRevision(), input.getRevision())) throw stale();
        var values = values(input);
        Set<String> accepted = new HashSet<>();
        List<FieldDto> snapshot = new ArrayList<>();
        for (var field : schema.getFields()) {
            if (field.isArchived()) continue;
            accepted.add(field.getKey());
            String answer = normalise(values.get(field.getKey()));
            if ((field.isRequired() && answer == null) || (answer != null && (answer.length() > 320
                    || ("CHOICE".equals(field.getType()) && !field.getChoices().contains(answer))))) throw invalid();
            field.setValue(answer);
            snapshot.add(field);
        }
        if (!accepted.containsAll(values.keySet())) throw invalid();
        // Les anciens clients peuvent déposer tant que tous les suppléments obligatoires sont satisfaits.
        // La version initiale vide a exactement le sens d'une réception historique sans champ supplémentaire.
        return schema.getRevision() == 0 && snapshot.isEmpty() ? null
                : ReceiptSchemaCodec.write(new ReceiptSchemaDto(schema.getRevision(), snapshot));
    }

    /** Une configuration republiée ne doit pas invalider la retransmission d'une réception déjà acquittée en base. */
    boolean matches(String stored, ReceiptInputDto input) {
        var snapshot = stored == null ? new ReceiptSchemaDto(0L, List.of()) : ReceiptSchemaCodec.read(stored);
        if (input != null && !Objects.equals(input.getRevision(), snapshot.getRevision())) return false;
        var values = values(input);
        Set<String> accepted = new HashSet<>();
        for (var field : snapshot.getFields()) {
            accepted.add(field.getKey());
            if (!Objects.equals(field.getValue(), normalise(values.get(field.getKey())))) return false;
        }
        return accepted.containsAll(values.keySet());
    }

    private Map<String, String> values(ReceiptInputDto input) {
        return input == null || input.getValues() == null ? Map.of() : input.getValues();
    }
    private String normalise(String value) { return value == null || value.isBlank() ? null : value.strip(); }
    private boolean validText(String value, int max) { return value != null && !value.isBlank() && value.length() <= max; }
    private AssignmentException invalid() {
        log.debug("Champ de réception refusé [contrainteDeDéfinitionOuDeRéponse]");
        return new AssignmentException("audit.receipt.fields.invalid");
    }
    private AssignmentException stale() {
        log.debug("Formulaire de réception refusé [révisionPérimée]");
        return new AssignmentException("audit.receipt.schema.changed");
    }
}
