package com.calinfo.naoaudit;

import com.calinfo.naoaudit.assignment.*;
import com.calinfo.naoaudit.assignment.impl.AssignmentServiceImpl;
import com.calinfo.naoaudit.support.LogCapture;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.calinfo.naoaudit.identity.*;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.zip.ZipInputStream;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exerce les vraies migrations et transactions avec des identités injectées, indépendamment du fournisseur OIDC. */
@SpringBootTest(properties = {
        "spring.liquibase.contexts=test", "spring.jpa.hibernate.ddl-auto=none",
        "NAO_PUBLIC_ORIGIN=http://localhost:8080", "NAO_OIDC_ISSUER=http://localhost:8080/identity/realms/nao",
        "NAO_OIDC_INTERNAL=http://localhost:8081/identity/realms/nao", "NAO_OIDC_SECRET=test-only",
        "NAO_COOKIE_SECURE=false"
})
@Import(AssignmentWorkflowTest.Config.class)
class AssignmentWorkflowTest {
    @TestConfiguration(proxyBeanMethods=false)
    static class Config {
        @Bean @Primary TestIdentity identity() { return new TestIdentity(); }
    }

    /** Un essai PostgreSQL doit cibler une base de test dédiée avant le lancement de Liquibase et des fixtures. */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        String url = System.getProperty("audit.test.datasource-url", "jdbc:h2:mem:auditworkflow;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        if (!url.startsWith("jdbc:h2:mem:") && !url.matches("jdbc:postgresql://[a-zA-Z0-9._:-]+/nao_audit_workflow_test")) {
            throw new IllegalArgumentException("Une base PostgreSQL dédiée nao_audit_workflow_test est requise.");
        }
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getProperty("audit.test.username", "sa"));
        properties.add("spring.datasource.password", () -> System.getProperty("audit.test.password", ""));
    }

    static class TestIdentity implements CurrentActorService {
        AuditActor actor;
        public AuditActor current() { return actor; }
    }
    @Autowired AssignmentService service;
    @Autowired DashboardService dashboard;
    @Autowired ReceiptSchemaService forms;
    @Autowired AssignmentReadRepository missions;
    @Autowired TestIdentity identity;
    @Autowired JdbcOperations sql;
    @Autowired WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void fixtures() {
        // Les tests de missions utilisent le véritable routage MVC avec un acteur de test ;
        // IdentityAccessIntegrationTest vérifie séparément la chaîne de sécurité OIDC et XSRF.
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        for (String table:List.of("audit_event","audit_document","audit_request","audit_member",
                "audit_assignment","audit_portfolio","identity_profile"))
            sql.update("delete from "+table);
        sql.update("delete from audit_receipt_form where revision > 0");
        for (String org:List.of("laguna","other"))
            sql.update("insert into audit_portfolio(id,name,division,division_head,approved,ministry,reference_required) values(?,?,'North','head',true,true,?)",
                    org,org,org.equals("laguna"));
        for (String[] person:List.of(new String[]{"lead","TEAM_LEADER"},new String[]{"audit","AUDITOR"}))
            sql.update("insert into identity_profile(username,display_name,roles,division,enabled) values(?,?,?,'North',true)",
                    person[0],person[0],person[1]);
    }

    private void as(String username,String role,String org) {
        identity.actor=new AuditActor(username,username,Set.of(role),"North",org);
    }
    private static MockMultipartFile file(String name) {
        return new MockMultipartFile("file",name,"text/plain","Fictional evidence".getBytes(StandardCharsets.UTF_8));
    }
    private ActionDto command(String action,String text) {
        var result=new ActionDto();
        result.setAction(action);
        result.setText(text);
        return result;
    }

    /** Vérifie les actions de chaque intervenant, le contrôle des pièces et le scellement du dossier ministériel. */
    @Test void routesApprovesTracksEvidenceAndFilesAllRequiredDeliverables() throws Exception {
        as("delegate","AUDITEE","laguna");
        var created=service.create("laguna","2026",file("accounts.txt"),null);
        String id=created.getId();
        assertEquals("RECEIVED",created.getStatus());
        assertNull(created.getDivisionHead());
        as("head","DIVISION_HEAD",null);
        assertEquals("head",service.read(id).getDivisionHead());
        var assign=command("ASSIGN_TEAM",null);
        assign.setPersonIds(List.of("lead","audit"));
        service.act(id,assign);
        as("lead","TEAM_LEADER",null);
        String plan="Inspect balances, receipts and disclosures. ".repeat(14);
        service.act(id,command("SAVE_PLAN",plan));
        service.act(id,command("SUBMIT_PLAN",null));
        // L'identité du soumissionnaire reste déterminante même si elle dispose également d'un rôle comité.
        as("lead","COMMITTEE",null);
        assertThrows(ApplicationSecurityException.class,()->service.act(id,command("APPROVE_PLAN",null)));
        as("member","COMMITTEE",null);
        service.act(id,command("APPROVE_PLAN",null));
        as("audit","AUDITOR",null);
        var execution=service.act(id,command("OPEN_REQUEST","Please provide the reconciliation."));
        String request=execution.getRequests().getFirst().getId();
        assertEquals(request, dashboard.read().getOpenRequests().getData().getFirst().getId());
        String internal=service.upload(id,"EVIDENCE",request,null,file("workpaper.txt")).getDocuments().stream()
                .filter(d->"workpaper.txt".equals(d.getName())).findFirst().orElseThrow().getId();
        as("lead","TEAM_LEADER",null);
        assertThrows(ApplicationSecurityException.class,()->service.act(id,command("COMPLETE_FIELDWORK",null)));
        as("delegate","AUDITEE","laguna");
        var external=service.read(id);
        assertNull(external.getPlan());
        assertTrue(external.getHistory().isEmpty());
        assertTrue(external.getAuditors().isEmpty());
        assertFalse(external.getDocuments().stream().anyMatch(d->d.getId().equals(internal)));
        assertThrows(AssignmentException.class,()->service.download(id,internal));
        assertThrows(AssignmentException.class,()->service.upload(id,"EVIDENCE","other-request",null,file("proof.txt")));
        mvc.perform(multipart("/api/v1/assignments/{id}/documents", id).file(file("proof.txt"))
                .param("kind", "EVIDENCE").param("request-id", request)).andExpect(status().isOk());
        var ownEvidence=service.read(id).getDocuments().stream()
                .filter(d->"proof.txt".equals(d.getName())).findFirst().orElseThrow();
        assertEquals("proof.txt",service.download(id,ownEvidence.getId()).name());
        var answer=command("ANSWER_REQUEST","Please see the attached reconciliation.");
        answer.setRequestId(request);
        service.act(id,answer);
        assertEquals(0, dashboard.read().getOpenRequests().getCount());
        as("lead","TEAM_LEADER",null);
        service.act(id,command("COMPLETE_FIELDWORK",null));
        var letter=service.act(id,command("CREATE_LETTER","Review the monthly approval process."));
        String draft=letter.getDocuments().stream().filter(d->"DRAFT".equals(d.getState())).findFirst().orElseThrow().getId();
        // Une pièce refusée après le début du remplacement doit restituer l'état du brouillon.
        assertThrows(AssignmentException.class,()->service.upload(id,"MANAGEMENT_LETTER",null,draft,file("bad.exe")));
        assertEquals("DRAFT",service.read(id).getDocuments().stream().filter(d->d.getId().equals(draft)).findFirst().orElseThrow().getState());
        mvc.perform(multipart("/api/v1/assignments/{id}/documents", id).file(file("letter.txt"))
                .param("kind", "MANAGEMENT_LETTER").param("document-id", draft)).andExpect(status().isOk());
        assertEquals("SUPERSEDED", service.read(id).getDocuments().stream()
                .filter(document -> draft.equals(document.getId())).findFirst().orElseThrow().getState());
        service.upload(id,"AUDIT_REPORT",null,null,file("report.txt"));
        // Le simple chargement du rapport ne doit pas anticiper la décision d'émission.
        assertEquals(0, dashboard.read().getIssuedReports().getCount());
        issueAll(id);
        assertEquals(1, dashboard.read().getIssuedReports().getCount());
        as("registry","REGISTRY",null);
        assertThrows(ApplicationSecurityException.class,()->service.act(id,command("FILE_REGISTRY",null)));
        as("lead","TEAM_LEADER",null);
        service.upload(id,"MINISTRY_REFERENCE",null,null,file("reference.txt"));
        issueAll(id);
        as("registry","REGISTRY",null);
        var filed=service.act(id,command("FILE_REGISTRY",null));
        assertEquals("REG-"+created.getReference(),filed.getRegistryReference());
        assertTrue(filed.isRegistryPackageAvailable());
        mvc.perform(get("/api/v1/assignments/{id}/registry-packages/current", id)).andExpect(status().isOk());
        var closed=service.act(id,command("CLOSE",null));
        assertEquals("CLOSED",closed.getStatus());
        assertTrue(closed.getActions().isEmpty());
        // Une mission classée ou clôturée est exportable même si elle n'a plus de commandes d'écriture.
        as("administrator", "ADMIN", null);
        assertRegistryPackage(closed);
    }

    /** Vérifie la transmission réelle des octets, des empreintes, des décisions et des versions remplacées. */
    private void assertRegistryPackage(AssignmentResource closed) throws Exception {
        byte[] response = mvc.perform(get("/api/v1/assignments/{id}/registry-packages/current", closed.getId()))
                .andExpect(status().isOk()).andExpect(content().contentType("application/zip"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsByteArray();
        Map<String, byte[]> files = new HashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(response))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                assertNull(files.put(entry.getName(), zip.readAllBytes()), "Les entrées du ZIP doivent être uniques.");
            }
        }
        String manifest = new String(files.get("manifest.json"), StandardCharsets.UTF_8);
        assertEquals(closed.getRegistryReference(), JsonPath.read(manifest, "$.registryReference"));
        List<Map<String, Object>> entries = JsonPath.read(manifest, "$.entries");
        assertEquals(files.size() - 1, entries.size());
        Set<String> exported = new HashSet<>();
        for (var entry : entries) {
            String path = (String) entry.get("path");
            byte[] bytes = files.get(path);
            assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), entry.get("sha256"));
            assertEquals(bytes.length, ((Number) entry.get("size")).intValue());
            if (entry.get("document") instanceof Map<?, ?> document) {
                assertTrue(path.matches("documents/[0-9]{6}-[A-Za-z0-9._-]+"));
                String id = (String) document.get("id");
                exported.add(id);
                assertArrayEquals(service.download(closed.getId(), id).content(), bytes);
                assertEquals(closed.getDocuments().stream().filter(d -> d.getId().equals(id))
                        .findFirst().orElseThrow().getState(), document.get("state"));
            }
        }
        assertEquals(closed.getDocuments().size(), exported.size());
        assertTrue(closed.getDocuments().stream().anyMatch(d -> d.getState().equals("SUPERSEDED")));
        String history = new String(files.get("history.json"), StandardCharsets.UTF_8);
        List<String> ordered = JsonPath.read(history, "$[*].action");
        assertEquals("RECEIVE_STATEMENTS", ordered.getFirst());
        assertEquals("CLOSE", ordered.getLast());
        String requests = new String(files.get("requests.json"), StandardCharsets.UTF_8);
        assertEquals("Please see the attached reconciliation.", JsonPath.read(requests, "$[0].answer"));
        assertTrue(files.containsKey("case-file.json"));
    }

    /** Même l'administrateur attend le classement. Un rôle interne cumulé à AUDITEE ne livre jamais l'archive. */
    @Test void registryPackageEnforcesScopeRoleAndFilingBeforeSendingHeaders() throws Exception {
        as("registry","REGISTRY",null);
        var mission = service.create("laguna","2026",file("received.txt"),null);
        String route = "/api/v1/assignments/{id}/registry-packages/current";
        assertFalse(mission.isRegistryPackageAvailable());
        mvc.perform(get(route, mission.getId())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("audit.registry.not-filed"))
                .andExpect(header().doesNotExist("Content-Disposition"));
        sql.update("update audit_assignment set status='FILED', registry_ref='REG-TEST' where id=?", mission.getId());
        identity.actor = new AuditActor("mixed","Mixed", Set.of("AUDITEE","ADMIN"), "North", "laguna");
        assertFalse(service.read(mission.getId()).isRegistryPackageAvailable());
        mvc.perform(get(route, mission.getId())).andExpect(status().isForbidden());
        as("external","AUDITEE","other");
        mvc.perform(get(route, mission.getId())).andExpect(status().isNotFound());
        as("committee","COMMITTEE",null);
        mvc.perform(get(route, mission.getId())).andExpect(status().isForbidden());
    }

    /** Les agrégats et les files paginées ne doivent pas révéler même le nombre d'éléments d'un autre organisme. */
    @Test void dashboardSharesRegisterScopeAndCountsEveryRealRequest() throws Exception {
        as("registry", "REGISTRY", null);
        var first = service.create("laguna", "2025", file("accounts.txt"), null);
        var second = service.create("other", "2026", file("other.txt"), null);
        sql.update("update audit_assignment set team_leader='lead',status='IN_PROGRESS' where id=?", first.getId());
        sql.update("update audit_assignment set status='IN_PROGRESS' where id=?", second.getId());
        // Les identifiants fixent le départage lorsque toutes les demandes ont exactement le même instant.
        for (int i = 0; i < 8; i++) {
            sql.update("insert into audit_request(id,assignment_id,question,created_at) values(?,?,?,?)",
                    "request-" + i, i == 7 ? second.getId() : first.getId(), "Request " + i,
                    java.sql.Timestamp.from(java.time.Instant.parse("2026-01-01T00:00:00Z")));
        }
        String url = "/api/v1/dashboards/current";
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.stages.IN_PROGRESS").value(2))
                .andExpect(jsonPath("$.openRequests.count").value(8))
                .andExpect(jsonPath("$.openRequests.data.length()").value(5));

        identity.actor = new AuditActor("mixed", "Mixed", Set.of("AUDITEE", "ADMIN"), null, "other");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.stages.IN_PROGRESS").value(1))
                .andExpect(jsonPath("$.openRequests.count").value(1))
                .andExpect(jsonPath("$.openRequests.data[0].id").value("request-7"));
        as("lead", "TEAM_LEADER", null);
        mvc.perform(get(url + "/entries").param("kind", "open-requests").param("start", "3").param("limit", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(7))
                .andExpect(jsonPath("$.data[*].id").value(org.hamcrest.Matchers.contains("request-3", "request-4")));
        as("unassigned", "AUDITOR", null);
        assertTrue(dashboard.read().getStages().isEmpty());
        assertEquals(0, dashboard.list("open-requests", 0, 5).getCount());
        identity.actor = new AuditActor("mixed", "Mixed", Set.of("AUDITEE", "ADMIN"), null, null);
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.stages").isEmpty())
                .andExpect(jsonPath("$.openRequests.count").value(0));
        mvc.perform(get(url + "/entries").param("kind", "any")).andExpect(status().isBadRequest());
        mvc.perform(get(url + "/entries").param("kind", "issued-reports").param("limit", "0"))
                .andExpect(status().isBadRequest());
    }

    /** Une publication modifie les nouveaux dépôts sans réinterpréter les pièces et formulaires déjà reçus. */
    @Test void receiptConfigurationValidatesSubmissionsAndPreservesSnapshotsAndRetries() throws Exception {
        as("registry", "REGISTRY", null);
        var legacyKey = UUID.randomUUID().toString();
        var legacy = service.create("other", "2024", file("legacy.txt"), legacyKey);
        assertNull(legacy.getReceiptFields());
        as("admin", "ADMIN", null);
        var field = new ReceiptSchemaDto.FieldDto("fund", "Fund", "CHOICE", true, false, List.of("A", "B"), null);
        var note = new ReceiptSchemaDto.FieldDto("note", "Internal reference supplied by depositor", "TEXT", false, false, List.of(), null);
        var first = forms.update(new ReceiptSchemaDto(0L, List.of(field, note)));
        assertEquals(1, first.getRevision());
        assertThrows(AssignmentException.class, () -> forms.update(new ReceiptSchemaDto(0L, List.of())));
        // Une clé antérieure au paramétrage continue à restituer l'ancienne mission, même après ajout d'un champ obligatoire.
        as("registry", "REGISTRY", null);
        var legacyReplay = service.create("other", "2024", file("legacy.txt"), legacyKey);
        assertEquals(legacy.getId(), legacyReplay.getId());
        assertNull(legacyReplay.getReceiptFields());
        identity.actor = new AuditActor("mixed", "Mixed", Set.of("AUDITEE", "ADMIN"), null, "laguna");
        assertThrows(ApplicationSecurityException.class, () -> forms.update(first));
        var file = file("accounts.txt");
        var input = new ReceiptInputDto();
        input.setRevision(1L);
        input.setValues(Map.of("fund", "outside"));
        assertThrows(AssignmentException.class, () -> service.create("laguna", "2026", file, null, input));
        assertThrows(AssignmentException.class, () -> service.create("laguna", "2026", file, null));
        input.setValues(Map.of("fund", "A", "note", "Original"));
        var key = UUID.randomUUID().toString();
        var result = mvc.perform(multipart("/api/v1/assignments").file(file)
                .file(new MockMultipartFile("receipt-fields", "fields.json", "application/json",
                        "{\"revision\":1,\"values\":{\"fund\":\"A\",\"note\":\"Original\"}}".getBytes(StandardCharsets.UTF_8)))
                .param("organisation-id", "laguna").param("period", "2026").header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.receiptFields.fields[0].label").value("Fund"))
                .andExpect(jsonPath("$.receiptFields.fields[0].value").value("A")).andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        as("admin", "ADMIN", null);
        field.setArchived(true);
        note.setLabel("New label");
        forms.update(new ReceiptSchemaDto(1L, List.of(note, field)));
        // Le rejeu s'appuie sur la version de la mission, alors qu'une nouvelle clé doit suivre la version active.
        as("external", "AUDITEE", "laguna");
        assertEquals(List.of("note"), forms.read().getFields().stream().map(ReceiptSchemaDto.FieldDto::getKey).toList());
        assertEquals("audit.receipt.schema.changed", assertThrows(AssignmentException.class,
                () -> service.create("laguna", "2026", file, null, input)).getCode());
        identity.actor = new AuditActor("mixed", "Mixed", Set.of("AUDITEE", "ADMIN"), null, "laguna");
        var replay = service.create("laguna", "2026", file, key, input);
        assertEquals(id, replay.getId());
        assertEquals("Fund", replay.getReceiptFields().getFields().getFirst().getLabel());
        assertEquals("Original", replay.getReceiptFields().getFields().get(1).getValue());
        input.setValues(Map.of("fund", "B", "note", "Original"));
        assertEquals("audit.receipt.changed", assertThrows(AssignmentException.class,
                () -> service.create("laguna", "2026", file, key, input)).getCode());
        input.setRevision(2L);
        assertThrows(AssignmentException.class, () -> service.create("laguna", "2026", file, null, input));
        input.setValues(Map.of());
        assertEquals("New label", service.create("laguna", "2026", file, null, input).getReceiptFields().getFields().getFirst().getLabel());
    }

    /** Deux administrateurs partant de la même version ne doivent jamais s'écraser silencieusement. */
    @Test void concurrentReceiptFormPublicationsKeepOnlyOneSuccessor() throws Exception {
        as("admin", "ADMIN", null);
        var start = new CountDownLatch(1);
        java.util.concurrent.Callable<String> publish = () -> {
            var fields = new ReceiptSchemaDto(0L, List.of(new ReceiptSchemaDto.FieldDto(
                    "source", "Source", "TEXT", false, false, List.of(), null)));
            start.await();
            try {
                forms.update(fields);
                return "published";
            } catch (AssignmentException failure) {
                return failure.getCode();
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(publish);
            var second = pool.submit(publish);
            start.countDown();
            assertEquals(Set.of("published", "audit.receipt.schema.changed"),
                    Set.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)));
        }
        assertEquals(1, forms.read().getRevision());
    }

    private void issueAll(String id) {
        for (var doc:service.read(id).getDocuments()) {
            if (Set.of("MANAGEMENT_LETTER","AUDIT_REPORT","MINISTRY_REFERENCE").contains(doc.getKind()) && "UPLOADED".equals(doc.getState())) {
                var issue=command("ISSUE_DOCUMENT",null);
                issue.setDocumentId(doc.getId());
                service.act(id,issue);
            }
        }
    }

    /** La réception fournit un lien relisible. Une pièce reste restreinte à son parent et au périmètre de l'acteur. */
    @Test void receiptLocationAndDocumentRoutesKeepTheirOwnership() throws Exception {
        as("registry", "REGISTRY", null);
        String collection = "/api/v1/assignments";
        var statement = file("accounts.txt");
        // Seule la partie multipart utilise des tirets ; les propriétés des représentations JSON gardent leur nom.
        mvc.perform(multipart(collection).file(statement).param("organisationId", "laguna").param("period", "2026"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("error.invalid-request"));
        var created = mvc.perform(multipart(collection).file(statement).param("organisation-id", "laguna").param("period", "2026"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        String id = JsonPath.read(created.getContentAsString(), "$.id");
        String documentId = JsonPath.read(created.getContentAsString(), "$.documents[0].id");
        String location = created.getHeader("Location");
        assertEquals(collection + "/" + id, location);
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        String document = collection + "/{assignment-id}/documents/{document-id}";
        mvc.perform(get(document, id, documentId)).andExpect(status().isOk())
                .andExpect(content().contentType("application/octet-stream")).andExpect(content().bytes(statement.getBytes()));

        var other = service.create("other", "2026", file("other.txt"), null);
        mvc.perform(get(document, other.getId(), documentId)).andExpect(status().isNotFound());
        as("delegate", "AUDITEE", "other");
        mvc.perform(get("/api/v1/catalogues/current")).andExpect(status().isOk())
                .andExpect(jsonPath("$.organisations.length()").value(1))
                .andExpect(jsonPath("$.organisations[0].id").value("other"));
        mvc.perform(get(document, id, documentId)).andExpect(status().isNotFound());
    }

    /** Le catalogue indépendant conserve la priorité externe et les règles distinctes du portefeuille et du personnel. */
    @Test void currentCatalogueKeepsPortfolioAndStaffScopesSeparate() throws Exception {
        sql.update("update audit_portfolio set name = 'Agency' where id in ('laguna', 'other')");
        sql.update("update audit_portfolio set division = 'South' where id = 'other'");
        sql.update("update identity_profile set roles = 'AUDITOR,TEAM_LEADER' where username = 'lead'");
        sql.update("insert into identity_profile(username,display_name,roles,division,enabled) "
                + "values('south-member','Member','AUDITOR','South',true),('suspended','Former','AUDITOR','North',false)");
        // Un profil dont le rôle AUDITEE prime ne pourra ni prendre la direction d'un dossier ni intervenir dans son équipe.
        sql.update("insert into identity_profile(username,display_name,roles,division,organisation,enabled) "
                + "values('mixed-staff','Delegate','AUDITEE,DIVISION_HEAD,TEAM_LEADER,AUDITOR','North','laguna',true)");
        String url = "/api/v1/catalogues/current";

        // Le registre étend le portefeuille du chef, mais pas le périmètre des profils proposés par le chef.
        identity.actor = new AuditActor("head", "Head", Set.of("REGISTRY", "DIVISION_HEAD", "ADMIN"), "North", null);
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.canReceive").value(true))
                .andExpect(jsonPath("$.organisations[*].id").value(org.hamcrest.Matchers.contains("laguna", "other")))
                .andExpect(jsonPath("$.managementHeads[?(@.id == 'mixed-staff')]").isEmpty())
                .andExpect(jsonPath("$.people[*].id").value(org.hamcrest.Matchers.containsInAnyOrder("lead", "lead", "audit")))
                .andExpect(jsonPath("$.people[?(@.id == 'lead')].role").value(org.hamcrest.Matchers.containsInAnyOrder("TEAM_LEADER", "AUDITOR")));
        var mission = service.create("laguna", "2026", file("accounts.txt"), null);
        var team = command("ASSIGN_TEAM", null);
        team.setPersonIds(List.of("mixed-staff", "audit"));
        assertEquals("audit.team.invalid", assertThrows(AssignmentException.class,
                () -> service.act(mission.getId(), team)).getCode());

        identity.actor = new AuditActor("delegate", "Delegate", Set.of("REGISTRY", "AUDITEE"), "North", "other");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.canReceive").value(true))
                .andExpect(jsonPath("$.organisations[*].id").value(org.hamcrest.Matchers.contains("other")))
                .andExpect(jsonPath("$.organisations[0].divisionHead").doesNotExist())
                .andExpect(jsonPath("$.people").isEmpty());

        // Un organisme absent ne permet pas de basculer sur le rôle interne, même pour l'ouverture du formulaire.
        identity.actor = new AuditActor("delegate", "Delegate", Set.of("REGISTRY", "AUDITEE"), "North", null);
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.canReceive").value(false))
                .andExpect(jsonPath("$.organisations").isEmpty()).andExpect(jsonPath("$.people").isEmpty());
    }

    /** Un visa désigne une version. Le réviseur est distinct de l'auteur et du soumissionnaire,
     * même s'il cumule des rôles. Une version retournée ou remplacée ne peut plus être émise. */
    @Test void independentlyReviewsEachDeliverableVersionBeforeIssue() throws Exception {
        as("registry","REGISTRY",null);
        sql.update("update audit_portfolio set review_required = true where id='laguna'");
        var mission = service.create("laguna","2026",file("statements.txt"),null);
        sql.update("update audit_portfolio set review_required = false where id='laguna'");
        String id = mission.getId();
        assertTrue(service.read(id).isReviewRequired());
        assertFalse(service.create("laguna","2027",file("next.txt"),null).isReviewRequired());
        sql.update("update audit_assignment set status='REPORTING', team_leader='lead' where id=?",id);
        sql.update("insert into audit_member(assignment_id,username) values(?,'audit')",id);
        as("audit","AUDITOR",null);
        var produced = service.act(id,command("CREATE_LETTER","First version"));
        String letter = documentId(produced,"MANAGEMENT_LETTER","DRAFT");
        String report = documentId(service.upload(id,"AUDIT_REPORT",null,null,file("report.txt")),"AUDIT_REPORT","UPLOADED");
        as("lead","TEAM_LEADER",null);
        assertThrows(ApplicationSecurityException.class,()->documentAction(id,letter,"ISSUE_DOCUMENT",null));
        documentAction(id,letter,"SUBMIT_DOCUMENT",null);
        documentAction(id,report,"SUBMIT_DOCUMENT",null);
        for (String prohibited : List.of("audit","lead")) {
            identity.actor = new AuditActor(prohibited,prohibited,Set.of("COMMITTEE","TEAM_LEADER","AUDITOR"),"North",null);
            assertThrows(ApplicationSecurityException.class,()->documentAction(id,letter,"APPROVE_DOCUMENT",null));
        }
        as("committee","COMMITTEE",null);
        documentAction(id,report,"APPROVE_DOCUMENT",null);
        assertThrows(AssignmentException.class,()->documentAction(id,letter,"RETURN_DOCUMENT"," "));
        var returned = documentAction(id,letter,"RETURN_DOCUMENT","Correct the addressee.");
        assertTrue(returned.getHistory().stream().anyMatch(e -> "RETURN_DOCUMENT".equals(e.getAction())
                && e.getDetail().contains("Correct the addressee.") && e.getDetail().contains(letter)));
        as("lead","TEAM_LEADER",null);
        // Le rapport a un visa : l'action générale ISSUE_DOCUMENT est disponible, mais pas sur la lettre retournée.
        assertThrows(AssignmentException.class,()->documentAction(id,letter,"ISSUE_DOCUMENT",null));
        var replacedReport = service.upload(id,"AUDIT_REPORT",null,report,file("report-v2.txt"));
        assertEquals(report,documentId(replacedReport,"AUDIT_REPORT","SUPERSEDED"));
        String reportV2 = documentId(replacedReport,"AUDIT_REPORT","UPLOADED");
        assertThrows(ApplicationSecurityException.class,()->documentAction(id,reportV2,"ISSUE_DOCUMENT",null));
        String letterV2 = documentId(service.upload(id,"MANAGEMENT_LETTER",null,letter,file("letter-v2.txt")),"MANAGEMENT_LETTER","UPLOADED");
        String sheet = documentId(service.upload(id,"MINISTRY_REFERENCE",null,null,file("reference.txt")),"MINISTRY_REFERENCE","UPLOADED");
        for (String document : List.of(reportV2,letterV2,sheet)) {
            as("lead","TEAM_LEADER",null);
            documentAction(id,document,"SUBMIT_DOCUMENT",null);
            as("committee","COMMITTEE",null);
            documentAction(id,document,"APPROVE_DOCUMENT",null);
            as("lead","TEAM_LEADER",null);
            documentAction(id,document,"ISSUE_DOCUMENT",null);
        }
        as("registry","REGISTRY",null);
        assertEquals("FILED",service.act(id,command("FILE_REGISTRY",null)).getStatus());
        as("delegate","AUDITEE","laguna");
        mvc.perform(get("/api/v1/assignments/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[?(@.state == 'SUPERSEDED')]").isEmpty())
                .andExpect(jsonPath("$.documents[0].independentReviewer").doesNotExist());
    }

    private static String documentId(AssignmentResource mission, String kind, String state) {
        return mission.getDocuments().stream().filter(d -> kind.equals(d.getKind()) && state.equals(d.getState()))
                .findFirst().orElseThrow().getId();
    }

    private AssignmentResource documentAction(String mission, String doc, String operation, String text) {
        var action = command(operation,text);
        action.setDocumentId(doc);
        return service.act(mission,action);
    }

    /** Le retrait masque l'organisme lors des nouveaux dépôts, sans changer le nom, le routage ou le rejeu des missions existantes. */
    @Test void administersPortfolioWithoutRewritingHistoricalAssignments() throws Exception {
        sql.update("insert into identity_profile(username,display_name,roles,division,enabled) values('south-head','South Head','DIVISION_HEAD','South',true)");
        sql.update("insert into identity_profile(username,display_name,roles,division,organisation,enabled) "
                + "values('mixed-head','Delegate','AUDITEE,DIVISION_HEAD','South','other',true)");
        String url = "/api/v1/organisations";
        String body = """
                {"id":"new-body","name":"Original Body","divisionHead":"south-head","division":"Forged division",
                 "approved":true,"ministry":true,"referenceRequired":true}
                """;
        identity.actor = new AuditActor("external", "External", Set.of("ADMIN","AUDITEE"), null, "laguna");
        mvc.perform(post(url).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(get(url)).andExpect(status().isForbidden());
        mvc.perform(get(url + "/new-body")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/catalogues/current")).andExpect(jsonPath("$.canManageOrganisations").value(false))
                .andExpect(jsonPath("$.managementHeads").isEmpty());
        as("admin","ADMIN",null);
        mvc.perform(post(url).contentType("application/json").content(body.replace("south-head","audit")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("catalogue.head.invalid"));
        mvc.perform(post(url).contentType("application/json").content(body.replace("south-head","mixed-head")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("catalogue.head.invalid"));
        mvc.perform(post(url).contentType("application/json").content(body)).andExpect(status().isCreated())
                .andExpect(header().string("Location",url + "/new-body")).andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.division").value("South")).andExpect(jsonPath("$.changedBy").value("admin"));
        mvc.perform(post(url).contentType("application/json").content(body)).andExpect(status().isConflict());
        mvc.perform(get(url).param("limit","1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3)).andExpect(jsonPath("$.data.length()").value(1));
        as("registry","REGISTRY",null);
        String key = UUID.randomUUID().toString();
        var original = service.create("new-body","2026",file("accounts.txt"),key);

        as("admin","ADMIN",null);
        String changed = body.replace("Original Body","New Body").replace("\"approved\":true","\"revision\":0,\"approved\":false");
        mvc.perform(put(url + "/new-body").contentType("application/json").content(changed))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
        mvc.perform(put(url + "/new-body").contentType("application/json").content(changed))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("catalogue.stale"));
        mvc.perform(get("/api/v1/catalogues/current")).andExpect(jsonPath("$.organisations[?(@.id == 'new-body')]").isEmpty());
        mvc.perform(get(url + "/new-body")).andExpect(jsonPath("$.approved").value(false));
        as("registry","REGISTRY",null);
        assertEquals("Original Body",service.read(original.getId()).getOrganisation());
        assertEquals(original.getId(),service.create("new-body","2026",file("accounts.txt"),key).getId());
        assertEquals(1,service.list(0,10,"Original Body","").getCount());
        assertEquals(0,service.list(0,10,"New Body","").getCount());
        assertThrows(AssignmentException.class,()->service.create("new-body","2027",file("next.txt"),null));
        as("admin","ADMIN",null);
        mvc.perform(put(url+"/new-body").contentType("application/json").content(changed.replace("\"revision\":0,\"approved\":false","\"revision\":1,\"approved\":true")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
        as("registry","REGISTRY",null);
        assertEquals("New Body",service.create("new-body","2027",file("next.txt"),null).getOrganisation());
    }

    /** Le total et le contenu doivent partager le même filtre organisationnel, y compris pour une page vide. */
    @Test void restrictsCreationListingAndDownloadsToAuthenticatedOrganisation() {
        as("registry","REGISTRY",null);
        service.create("laguna","2026",file("accounts.txt"),null);
        var other=service.create("other","2026",file("other.txt"),null);
        assertTrue(other.isMinistry());
        assertFalse(other.isReferenceRequired());
        as("delegate","AUDITEE","laguna");
        assertEquals(1,service.list(0,10,"","").getCount());
        var empty=service.list(1,10,"","RECEIVED");
        assertTrue(empty.getData().isEmpty());
        assertEquals(1,empty.getCount());
        assertThrows(AssignmentException.class,()->service.create("other","2026",file("bad.txt"),null));
        assertThrows(AssignmentException.class,()->service.read(other.getId()));
        assertThrows(AssignmentException.class,()->service.download(other.getId(),other.getDocuments().getFirst().getId()));
        as("unassigned","AUDITOR",null);
        assertEquals(0,service.list(0,1,"","").getCount());
        as("admin","ADMIN",null);
        assertThrows(ApplicationSecurityException.class,()->service.create("laguna","2026",file("admin.txt"),null));
        assertTrue(service.read(other.getId()).getActions().isEmpty());
    }

    /** Les deux champs recherchables acceptent du texte littéral, y compris les métacaractères de LIKE. */
    @Test void searchesLiteralTextAcrossReferenceAndOrganisationWithStablePages() {
        sql.update("update audit_portfolio set name = ? where id = 'laguna'", "Laguna FY%_! Council");
        // L'ordre d'insertion inverse l'ordre attendu pour les deux dossiers de même date et de même statut.
        registerMission("b", "other", "REF-fY%_!-B", "PLANNING");
        registerMission("a", "laguna", "REF-A", "PLANNING");
        registerMission("c", "other", "REF-FY%_!-C", "RECEIVED");
        sql.update("update audit_assignment set updated_at = ? where id = 'c'",
                java.time.OffsetDateTime.parse("2026-12-02T10:00:00Z"));
        registerMission("percent-decoy", "other", "REF-FYextra_!", "PLANNING");
        registerMission("underscore-decoy", "other", "REF-FY%x!", "PLANNING");
        registerMission("escape-decoy", "other", "REF-FY%_", "PLANNING");

        as("registry", "REGISTRY", null);
        String query = "fy%_!";
        assertPage(0, 10, query, "", 3, "c", "a", "b");
        assertPage(0, 10, query, "PLANNING", 2, "a", "b");
        assertPage(1, 2, query, "PLANNING", 2, "b");
        assertPage(5, 2, query, "PLANNING", 2);
        // Un autre client Java peut fournir la page standard sans tri : le repository garde
        // le même filtre littéral et départage toujours les dates égales par identifiant.
        var second = missions.findByStatusAndRegisterText("PLANNING", query, PageRequest.of(1, 1));
        assertEquals(2, second.getTotalElements());
        assertEquals(List.of("b"), second.map(AssignmentEntity::getId).getContent());
    }

    /** Le cumul des rôles internes réunit les affectations ; un rôle externe borne toutes les variantes à son organisme. */
    @Test void combinesStaffAssignmentsAndLimitsMixedExternalRolesToTheirOrganisation() {
        registerMission("a", "laguna", "SHARED-head", "PLANNING");
        registerMission("b", "other", "SHARED-lead", "RECEIVED");
        registerMission("c", "other", "REF-member", "PLANNING");
        registerMission("d", "other", "SHARED-south", "PLANNING");
        registerMission("e", "laguna", "REF-unassigned", "PLANNING");
        sql.update("update audit_assignment set division_head = 'sam', team_leader = 'sam' where id = 'a'");
        sql.update("update audit_assignment set team_leader = 'sam' where id = 'b'");
        sql.update("insert into audit_member(assignment_id,username) values('c','sam')");
        sql.update("update audit_assignment set division_head = 'sam', division = 'South' where id = 'd'");

        identity.actor = new AuditActor("sam", "Sam", Set.of("DIVISION_HEAD", "TEAM_LEADER", "AUDITOR"), "North", null);
        assertPage(0, 10, "", "", 3, "a", "b", "c");
        assertPage(0, 10, "", "PLANNING", 2, "a", "c");
        assertPage(0, 10, "shared", "", 2, "a", "b");
        assertPage(0, 10, "shared", "PLANNING", 1, "a");
        assertPage(2, 2, "shared", "PLANNING", 1);
        assertEquals("c", service.read("c").getId());
        assertThrows(AssignmentException.class, () -> service.read("d"));

        // Le même identifiant est inscrit dans trois fonctions : seul le rôle effectivement porté compte.
        as("sam", "DIVISION_HEAD", null);
        assertPage(0, 10, "", "", 1, "a");
        as("sam", "TEAM_LEADER", null);
        assertPage(0, 10, "", "", 2, "a", "b");
        as("sam", "AUDITOR", null);
        assertPage(0, 10, "", "", 1, "c");

        identity.actor = new AuditActor("sam", "Sam", Set.of("AUDITEE", "ADMIN", "TEAM_LEADER"), "North", "laguna");
        assertPage(0, 10, "", "", 2, "a", "e");
        assertPage(0, 10, "", "RECEIVED", 0);
        assertPage(0, 10, "shared", "", 1, "a");
        assertPage(0, 10, "shared", "PLANNING", 1, "a");
        assertThrows(AssignmentException.class, () -> service.read("b"));
    }

    /** Fige les clés et l'horodatage pour vérifier le départage de dossiers créés au même instant. */
    private void registerMission(String id, String organisation, String reference, String status) {
        sql.update("""
                insert into audit_assignment(id, organisation_id, reference, status, updated_at,
                       division, division_head, ministry, reference_required, period, organisation_name)
                values(?, ?, ?, ?, ?, 'North', 'head', true, false, '2026', (select name from audit_portfolio where id = ?))
                """, id, organisation, reference, status, java.time.OffsetDateTime.parse("2026-12-01T10:00:00Z"), organisation);
    }

    /** Vérifie séparément le total avant pagination et la séquence exacte d'identifiants effectivement rendue. */
    private void assertPage(int start, int limit, String query, String status, long expectedCount, String... expectedIds) {
        var page = service.list(start, limit, query, status);
        assertAll(() -> assertEquals(expectedCount, page.getCount()),
                () -> assertEquals(List.of(expectedIds), page.getData().stream().map(AssignmentResource::getId).toList()));
    }

    /** Deux dépôts réels d'un même exercice sont permis ; seule la réémission d'une même intention est fusionnée. */
    @Test void replaysOneReceiptWithoutForbiddingDistinctSubmissionsForTheSamePeriod() {
        as("registry","REGISTRY",null);
        String key=UUID.randomUUID().toString();
        var first=service.create("laguna","2026",file("report.txt"),key);
        var replay=service.create("laguna","2026",file("report.txt"),key);
        assertEquals(first.getId(),replay.getId());
        assertEquals(2,replay.getHistory().size());
        assertThrows(AssignmentException.class,()->service.create("laguna","2026",file("another.txt"),key));
        var distinct=service.create("laguna","2026",file("report.txt"),UUID.randomUUID().toString());
        assertNotEquals(first.getId(),distinct.getId());
        assertEquals(2,service.list(0,50,"","").getCount());
    }

    /** Les traces distinguent le rejeu, le conflit et la transition réelle ; les clés et données de la mission restent privées. */
    @Test void explainsReceiptAndTransitionWithoutChangingTheirOutcome() throws ClassNotFoundException {
        String period = "publication-confidentielle";
        String filename = "direction-confidentielle.txt";
        String unknownAction = "commande-confidentielle";
        for (Level level : List.of(Level.DEBUG, Level.INFO)) {
            String key = UUID.randomUUID().toString();
            // La catégorie du lecteur de pièces reste vérifiable depuis le contrat public du service ;
            // rendre sa classe d'implémentation publique uniquement pour ce test exposerait son détail.
            Class<?> uploadCategory = Class.forName(AssignmentServiceImpl.class.getPackageName() + ".AuditUpload");
            try (var capture = new LogCapture(AssignmentServiceImpl.class, level);
                 var uploads = new LogCapture(uploadCategory, level)) {
                as("utilisateur-confidentiel", "REGISTRY", null);
                var mission = service.create("laguna", period, file(filename), key);
                assertEquals(mission.getId(), service.create("laguna", period, file(filename), key).getId());
                assertEquals("audit.receipt.changed", assertThrows(AssignmentException.class,
                        () -> service.create("laguna", period, file("autre.txt"), key)).getCode());
                assertEquals("audit.file.type", assertThrows(AssignmentException.class,
                        () -> service.create("laguna", period, file("refus-confidentiel.inconnu"), null)).getCode());
                as("head", "DIVISION_HEAD", null);
                assertThrows(ApplicationSecurityException.class, () -> service.act(mission.getId(), command(unknownAction, null)));
                assertThrows(ApplicationSecurityException.class, () -> service.act(mission.getId(), command("APPROVE_PLAN", null)));
                var assign = command("ASSIGN_TEAM", null);
                assign.setPersonIds(List.of("lead", "audit"));
                assertEquals("PLANNING", service.act(mission.getId(), assign).getStatus());
                if (level == Level.DEBUG) {
                    String messages = String.join("\n", capture.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
                    assertTrue(messages.contains("nouvelle mission"));
                    assertTrue(messages.contains("Réception rejouée"));
                    assertTrue(messages.contains("Réception en conflit"));
                    assertTrue(messages.contains("périmètre=division, verrouObtenu=true"));
                    assertTrue(messages.contains("Commande de mission refusée [action=NON_RECONNU, étatInitial=RECEIVED"));
                    assertTrue(messages.contains("Commande de mission refusée [action=APPROVE_PLAN, étatInitial=RECEIVED"));
                    assertTrue(messages.contains("action=ASSIGN_TEAM, étatInitial=RECEIVED, étatObtenu=PLANNING"));
                    String fileMessages = String.join("\n", uploads.list.stream().map(ILoggingEvent::getFormattedMessage).toList());
                    assertTrue(fileMessages.contains("octetsLus=" + file(filename).getSize()));
                    assertTrue(fileMessages.contains("extension absente ou non admise"));
                    for (String privateValue : List.of(period, filename, key, mission.getId(), unknownAction,
                            "utilisateur-confidentiel", "refus-confidentiel", "Fictional evidence")) {
                        assertFalse(messages.contains(privateValue) || fileMessages.contains(privateValue));
                    }
                } else {
                    assertTrue(capture.list.isEmpty());
                    assertTrue(uploads.list.isEmpty());
                }
            }
        }
    }

    /** Deux requêtes indépendantes ayant franchi simultanément la frontière HTTP partagent la même réception. */
    @Test void serializesConcurrentReceiptRetries() throws Exception {
        as("registry","REGISTRY",null);
        String key=UUID.randomUUID().toString();
        var start=new CountDownLatch(1);
        java.util.concurrent.Callable<String> submit=()->{
            start.await();
            return service.create("laguna","2026",file("accounts.txt"),key).getId();
        };
        try (var workers=Executors.newFixedThreadPool(2)) {
            var first=workers.submit(submit);
            var second=workers.submit(submit);
            start.countDown();
            assertEquals(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS));
        }
        assertEquals(1,service.list(0,50,"","").getCount());
    }
}
