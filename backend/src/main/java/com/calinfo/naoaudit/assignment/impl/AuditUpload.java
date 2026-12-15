package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AuditFile;
import java.io.IOException;
import com.calinfo.naoaudit.common.exception.TechnicalException;
import java.util.Locale;
import java.util.Set;
import com.calinfo.naoaudit.assignment.AssignmentException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MultipartFile;


/** Vérifie les propriétés du dépôt. Le diagnostic conserve les tailles et le motif du refus, jamais le nom ni le contenu. */
@Slf4j
final class AuditUpload {
    static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Set<String> EXTENSIONS = Set.of("pdf","txt","csv","xlsx","docx","png","jpg","jpeg");
    private AuditUpload() { }

    static AuditFile read(MultipartFile incoming) {
        if (incoming == null || incoming.isEmpty()) {
            log.debug("Lecture de pièce refusée : dépôt absent ou vide [piècePrésente={}]", incoming != null);
            throw new AssignmentException("audit.file.empty");
        }
        long declaredSize = incoming.getSize();
        if (declaredSize > MAX_BYTES) {
            log.debug("Lecture de pièce refusée avant ouverture [octetsDéclarés={}, maximum={}]", declaredSize, MAX_BYTES);
            throw new AssignmentException("audit.file.too-large");
        }
        String name = incoming.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 180 || name.contains("/") || name.contains("\\")
                || name.codePoints().anyMatch(Character::isISOControl)) {
            log.debug("Lecture de pièce refusée : nom de fichier invalide [nomPrésent={}]", name != null);
            throw new AssignmentException("audit.file.name");
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || !EXTENSIONS.contains(name.substring(dot+1).toLowerCase(Locale.ROOT))) {
            log.debug("Lecture de pièce refusée : extension absente ou non admise");
            throw new AssignmentException("audit.file.type");
        }
        // La lecture bornée protège aussi contre une taille déclarée différente de la taille réelle.
        try (var stream = incoming.getInputStream()) {
            byte[] data = stream.readNBytes((int)MAX_BYTES+1);
            if (data.length > MAX_BYTES) {
                log.debug("Lecture de pièce interrompue à la borne [octetsLus={}, maximum={}]", data.length, MAX_BYTES);
                throw new AssignmentException("audit.file.too-large");
            }
            if (data.length == 0) {
                log.debug("Lecture de pièce refusée : flux vide [octetsDéclarés={}]", declaredSize);
                throw new AssignmentException("audit.file.empty");
            }
            log.debug("Lecture de pièce acceptée [octetsDéclarés={}, octetsLus={}]", declaredSize, data.length);
            return new AuditFile(name.strip(),data);
        } catch (IOException ex) {
            throw new TechnicalException("Échec de lecture de la pièce déposée.", ex);
        }
    }
}
