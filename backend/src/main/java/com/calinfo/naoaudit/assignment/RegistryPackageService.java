package com.calinfo.naoaudit.assignment;

import java.io.IOException;
import java.io.OutputStream;

/** Fournit au contrôleur RegistryPackageController le versement d'une mission déjà classée. */
public interface RegistryPackageService {
    /** Contrôle le périmètre de la session avant l'envoi du premier octet HTTP. */
    Package prepare(String assignmentId);

    /** Le nom suggéré est indépendant des chemins internes. Le contenu ne charge qu'une pièce à la fois. */
    record Package(String filename, Body body) {}

    /** Le contrôleur prête le flux HTTP et en conserve la propriété ; une erreur interrompt le versement. */
    @FunctionalInterface
    interface Body {
        void writeTo(OutputStream destination) throws IOException;
    }
}
