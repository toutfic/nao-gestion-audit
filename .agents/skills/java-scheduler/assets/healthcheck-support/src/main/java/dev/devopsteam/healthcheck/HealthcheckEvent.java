/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

/**
 * Demande de relance locale identifiée par le nom stable du scheduler.
 * Le contrôleur résout l'UUID distant avant publication ; le listener appelle
 * ensuite le bean scheduler injecté pour conserver ses interceptions Spring.
 */
public class HealthcheckEvent {
    private String eventName;

    public HealthcheckEvent() {
    }

    public HealthcheckEvent(String eventName) {
        this.eventName = eventName;
    }

    public String getEventName() {
        return eventName;
    }

    public void setEventName(String eventName) {
        this.eventName = eventName;
    }
}
