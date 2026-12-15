package com.calinfo.naoaudit.assignment;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sert le ZIP de dépôt proposé par AssignmentView dans l'onglet Documents. */
@RestController
@RequestMapping("/api/v1/assignments/{assignment-id}/registry-packages")
class RegistryPackageController {
    private final RegistryPackageService packages;

    RegistryPackageController(RegistryPackageService packages) {
        this.packages = packages;
    }

    @GetMapping("/current")
    void download(@PathVariable("assignment-id") String id, HttpServletResponse response) throws IOException {
        // Ne fixer les en-têtes qu'après le contrôle : les erreurs 403/404/409 restent des réponses JSON normales.
        var archive = packages.prepare(id);
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(archive.filename(), StandardCharsets.UTF_8).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader("X-Accel-Buffering", "no");
        archive.body().writeTo(response.getOutputStream());
    }
}
