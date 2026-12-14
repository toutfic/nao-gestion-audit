/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

/**
 * États du protocole de supervision : la réussite correspond au ping sans
 * suffixe, pas à une commande d'arrêt du traitement.
 */
public enum PingPhase {
    START,
    SUCCESS,
    FAILURE
}
