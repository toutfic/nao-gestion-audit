/* Copyright (C) 2019 - 2026 CALINFO
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package dev.devopsteam.healthcheck;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Relie un point d'entrée planifié au nom stable du check distant.
 * L'annotation ne remplace ni le verrou distribué ni l'inscription au catalogue.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface HealthcheckScheduler {
    String value();
}
