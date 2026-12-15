package com.calinfo.naoaudit.assignment;

import org.springframework.web.bind.annotation.*;

/** ReceiptSettingsView publie le formulaire ; OperationForm le lit au moment où une nouvelle réception est ouverte. */
@RestController
@RequestMapping("/api/v1/receipt-forms")
class ReceiptSchemaController {
    private final ReceiptSchemaService service;
    ReceiptSchemaController(ReceiptSchemaService service) { this.service = service; }
    @GetMapping("/current") public ReceiptSchemaDto read() { return service.read(); }
    @PutMapping("/current") public ReceiptSchemaDto update(@RequestBody ReceiptSchemaDto input) { return service.update(input); }
}
