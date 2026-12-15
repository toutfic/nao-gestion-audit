package com.calinfo.naoaudit.catalogue;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Point d'entrée de CatalogueService.read() côté Angular. Le service Java déduit l'identité
 * de la session pour que le navigateur ne puisse pas choisir sa division ni son organisme.
 */
@RestController
@RequestMapping("/api/v1/catalogues")
class CatalogueController {
    private final CatalogueService catalogue;

    CatalogueController(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping("/current")
    CatalogueDto read() {
        return catalogue.read();
    }
}
