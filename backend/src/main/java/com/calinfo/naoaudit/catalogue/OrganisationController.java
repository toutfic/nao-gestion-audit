package com.calinfo.naoaudit.catalogue;

import com.calinfo.naoaudit.common.DynamicListDto;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Contrat interne de CatalogueService Angular. La liste administrative inclut les entrées inactives,
 * tandis que CatalogueController.read conserve le portefeuille opérationnel propre au demandeur. */
@RestController
@RequestMapping("/api/v1/organisations")
public class OrganisationController {
    private final OrganisationService organisations;

    OrganisationController(OrganisationService organisations) { this.organisations = organisations; }

    @GetMapping
    DynamicListDto<OrganisationResource> list(@RequestParam(defaultValue = "0") int start,
                                              @RequestParam(defaultValue = "25") int limit) {
        return organisations.list(start, limit);
    }

    @GetMapping("/{organisation-id}")
    OrganisationResource read(@PathVariable("organisation-id") String id) { return organisations.read(id); }

    @PostMapping
    ResponseEntity<OrganisationResource> create(@RequestBody OrganisationResource input) {
        var resource = organisations.create(input);
        return ResponseEntity.created(URI.create("/api/v1/organisations/" + resource.getId())).body(resource);
    }

    @PutMapping("/{organisation-id}")
    OrganisationResource update(@PathVariable("organisation-id") String id, @RequestBody OrganisationResource input) {
        return organisations.update(id, input);
    }
}
