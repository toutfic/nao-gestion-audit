/*
 * Copyright (C) 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

/**
 * Fournit un identifiant de corrélation par exécution, indépendamment du healthcheck.
 * Les appels s'emploient dans les arguments des logs INFO de début et de fin :
 * le premier geste du scheduler reste ainsi son log de début. Le traitement
 * demeure synchrone ; sa fin doit appeler end() dans un bloc finally.
 * Une pile conserve la trace appelante si des traitements sont imbriqués sur le
 * même thread. Le contexte est supprimé à la sortie pour permettre sa réutilisation.
 */
public final class SchedulerExecutionTrace {

    private static final ThreadLocal<Deque<String>> EXECUTIONS = new ThreadLocal<>();

    private SchedulerExecutionTrace() {
        // Le contexte appartient au thread d'exécution, pas à une instance de scheduler.
    }

    /** Crée un UUID neuf pour cette invocation, même si le même job vient d'être exécuté. */
    public static String begin() {
        Deque<String> executions = EXECUTIONS.get();
        if (executions == null) {
            executions = new ArrayDeque<>();
            EXECUTIONS.set(executions);
        }
        String executionId = UUID.randomUUID().toString();
        executions.push(executionId);
        return executionId;
    }

    /**
     * Restitue l'identifiant du début et nettoie le contexte de cette invocation.
     * Une absence anormale reste visible dans le log, sans lever une nouvelle
     * exception qui pourrait masquer l'erreur métier en cours de propagation.
     */
    public static String end() {
        Deque<String> executions = EXECUTIONS.get();
        if (executions == null || executions.isEmpty()) {
            EXECUTIONS.remove();
            return "absent";
        }
        String executionId = executions.pop();
        if (executions.isEmpty()) {
            EXECUTIONS.remove();
        }
        return executionId;
    }
}
