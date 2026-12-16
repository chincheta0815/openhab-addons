/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.huesync.internal.api.dto.enums;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Color palette selected for music synchronization.
 *
 * @author Rouven Weiler - Initial contribution
 * @see org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecutionMusic#getPalette()
 */

@NonNullByDefault
public enum Palette {
    HAPPYENERGETIC("happyEnergetic"),
    HAPPYCALM("happyCalm"),
    MELANCHOLICCALM("melancholicCalm"),
    MELANCHOLICENERGETIC("melancholicEnergetic"),
    NEUTRAL("neutral"),
    UNKNOWN("UNKNOWN");

    private final String enumValue;

    private Palette(String value) {
        enumValue = value;
    }

    public static Palette of(@Nullable String value) {
        for (Palette candidate : values()) {
            if (candidate.enumValue.equals(value) || candidate.name().equals(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
