package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentException;
import com.calinfo.naoaudit.assignment.AssignmentResource;
import com.calinfo.naoaudit.assignment.DocumentReadRepository;
import com.calinfo.naoaudit.assignment.RegistryPackageService;
import com.calinfo.naoaudit.common.exception.ApplicationSecurityException;
import com.calinfo.naoaudit.identity.CurrentActorService;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Prépare un instantané autorisé des métadonnées puis écrit les octets en dehors de la transaction.
 * Après classement, le contenu des pièces est scellé ; une clôture concomitante ne modifie ni les
 * documents ni le statut et la chronologie déjà capturés pour ce versement.
 */
@Slf4j
@Service
class RegistryPackageServiceImpl implements RegistryPackageService {
    private final CurrentActorService actors;
    private final AssignmentQueryService assignments;
    private final DocumentReadRepository documents;
    private final ObjectMapper json;

    RegistryPackageServiceImpl(CurrentActorService actors, AssignmentQueryService assignments,
                               DocumentReadRepository documents, ObjectMapper json) {
        this.actors = actors;
        this.assignments = assignments;
        this.documents = documents;
        this.json = json;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Package prepare(String id) {
        var actor = actors.current();
        var mission = assignments.visible(actor, id);
        boolean authorised = AssignmentPolicy.registryPackageReader(actor);
        boolean filed = AssignmentPolicy.isFiled(mission.getStatus(), mission.getRegistryReference());
        log.debug("Préparation du versement Registry [rôlePermis={}, dossierClassé={}]", authorised, filed);
        if (!authorised) throw new ApplicationSecurityException("audit.action.forbidden");
        if (!filed) throw new AssignmentException("audit.registry.not-filed");
        var snapshot = assignments.detail(actor, mission);
        // La transaction se termine avant que le navigateur commence à tirer une archive volumineuse.
        return new Package(safeName(snapshot.getReference()) + "-registry.zip", out -> write(snapshot, out));
    }

    private void write(AssignmentResource mission, OutputStream target) throws IOException {
        List<ManifestEntry> inventory = new ArrayList<>();
        try (var archive = new FilingZip(target)) {
            // Les noms fournis par les déposants restent dans le manifeste. Le préfixe unique et le nettoyage
            // empêchent collisions, traversées de répertoires et noms réservés lors de l'extraction du ZIP.
            int ordinal = 0;
            for (var header : mission.getDocuments()) {
                String name = String.format(Locale.ROOT, "documents/%06d-%s", ++ordinal, safeName(header.getName()));
                byte[] content = documents.findPackageContent(mission.getId(), header.getId())
                        .orElseThrow(AssignmentException::missing);
                inventory.add(entry(archive, name, content, header));
            }
            inventory.add(entry(archive, "history.json", json.writeValueAsBytes(mission.getHistory().reversed()), null));
            inventory.add(entry(archive, "requests.json", json.writeValueAsBytes(mission.getRequests()), null));
            // Le contrat de la fiche porte aussi les champs de réception paramétrés. Suivre sa sérialisation
            // conserve les valeurs historiques et les futures extensions sans incorporer de commandes d'interface.
            Map<String, Object> details = json.convertValue(mission, new TypeReference<>() {});
            details.keySet().removeAll(List.of("history", "requests", "documents", "actions", "registryPackageAvailable"));
            inventory.add(entry(archive, "case-file.json", json.writeValueAsBytes(details), null));
            var manifest = new Manifest(1, mission.getId(), mission.getReference(), mission.getRegistryReference(),
                    mission.getStatus(), "SHA-256", inventory);
            archive.putNextEntry(new ZipEntry("manifest.json"));
            archive.write(json.writeValueAsBytes(manifest));
            archive.closeEntry();
            archive.complete = true;
            log.debug("Versement Registry entièrement écrit [pièces={}, entréesInventoriées={}]", ordinal, inventory.size());
        }
    }

    /** Seul le contenu de la pièce courante est matérialisé. Aucune entité JPA portant ses octets n'est mise en cache. */
    private ManifestEntry entry(ZipOutputStream archive, String path, byte[] bytes,
                                AssignmentResource.DocumentDto document) throws IOException {
        archive.putNextEntry(new ZipEntry(path));
        archive.write(bytes);
        archive.closeEntry();
        return new ManifestEntry(path, bytes.length, sha256(bytes), document);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", impossible);
        }
    }

    private static String safeName(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.substring(0, Math.min(safe.length(), 120));
    }

    /** Ferme le compresseur, jamais le flux HTTP emprunté. Un échec laisse le ZIP sans répertoire central
     * afin qu'un logiciel d'archivage ne puisse pas valider comme complet un téléchargement tronqué. */
    private static final class FilingZip extends ZipOutputStream {
        private boolean complete;
        FilingZip(OutputStream target) { super(StreamUtils.nonClosing(target)); }
        @Override public void finish() throws IOException {
            if (complete) super.finish();
        }
    }

    /** Les métadonnées distinguent notamment les anciennes versions remplacées et les documents émis. */
    private record ManifestEntry(String path, long size, String sha256, AssignmentResource.DocumentDto document) {}
    private record Manifest(int version, String assignmentId, String assignmentReference, String registryReference,
                            String status, String digestAlgorithm, List<ManifestEntry> entries) {}
}
