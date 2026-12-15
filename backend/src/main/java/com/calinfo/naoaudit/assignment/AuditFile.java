package com.calinfo.naoaudit.assignment;

/** Copie bornée à 10 Mio, obtenue après contrôle de l'accès à la pièce et à sa mission. */
public record AuditFile(String name, byte[] content) { }
