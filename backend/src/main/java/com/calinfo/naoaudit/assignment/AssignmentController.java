package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.DynamicListDto;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Contrat HTTP du client Angular AssignmentService. {@link AssignmentService} vérifie les droits
 * à chaque lecture et écriture ; les actions présentées par AssignmentView peuvent avoir changé
 * depuis l'ouverture du formulaire.
 */
@RestController
@RequestMapping("/api/v1/assignments")
public class AssignmentController {
    private final AssignmentService service;
    public AssignmentController(AssignmentService service) { this.service = service; }

    @GetMapping
    public DynamicListDto<AssignmentResource> list(@RequestParam(defaultValue="0") int start,
            @RequestParam(defaultValue="50") int limit, @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="") String status) {
        return service.list(start, limit, q, status);
    }

    @GetMapping("/{assignment-id}")
    public AssignmentResource read(@PathVariable("assignment-id") String assignmentId) {
        return service.read(assignmentId);
    }

    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AssignmentResource> create(@RequestParam("organisation-id") String organisationId,
            @RequestParam String period, @RequestParam MultipartFile file,
            @RequestPart(value="receipt-fields", required=false) ReceiptInputDto fields,
            @RequestHeader(value="Idempotency-Key",required=false) String submissionKey) {
        var result = service.create(organisationId, period, file, submissionKey, fields);
        // OperationForm.createReceipt() peut rejouer le dépôt. L'adresse désigne la mission rendue,
        // qu'elle vienne d'être créée ou qu'elle ait déjà été enregistrée sous la même clé.
        return ResponseEntity.created(URI.create("/api/v1/assignments/" + result.getId())).body(result);
    }

    @PostMapping("/{assignment-id}/actions")
    public AssignmentResource act(@PathVariable("assignment-id") String assignmentId, @RequestBody ActionDto command) {
        // Le client Angular AssignmentService.apply() remet la fiche complète à OperationForm.completed :
        // AssignmentView.complete() remplace ensemble l'état, les pièces et les droits après validation.
        return service.act(assignmentId, command);
    }

    @PostMapping(value="/{assignment-id}/documents", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public AssignmentResource upload(@PathVariable("assignment-id") String assignmentId, @RequestParam String kind,
            @RequestParam(value="request-id", required=false) String requestId,
            @RequestParam(value="document-id", required=false) String documentId,
            @RequestParam MultipartFile file) {
        return service.upload(assignmentId, kind, requestId, documentId, file);
    }

    /** La pièce est représentée par ses octets ; le service contrôle son rattachement à la mission et sa visibilité. */
    @GetMapping("/{assignment-id}/documents/{document-id}")
    public ResponseEntity<byte[]> download(@PathVariable("assignment-id") String assignmentId,
                                          @PathVariable("document-id") String documentId) {
        var file = service.download(assignmentId, documentId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM).body(file.content());
    }
}
