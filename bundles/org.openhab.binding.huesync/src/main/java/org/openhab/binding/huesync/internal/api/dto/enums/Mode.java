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
 * Execution mode of the Sync Box. Synchronization is inactive in powersave and passthrough modes and active in video,
 * game, music, and ambient modes. HDMI is inactive in powersave mode.
 * <p>
 * Conversion returns {@link #UNKNOWN} for null or unrecognized values. Callers that need to retain an unrecognized
 * device response must keep the original DTO field; this conversion is not automatically used for JSON deserialization.
 *
 * @author Rouven Weiler - Initial contribution
 * @see org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution
 */

@NonNullByDefault
public enum Mode {
    POWERSAVE,
    PASSTHROUGH,
    VIDEO,
    GAME,
    MUSIC,
    AMBIENT,
    UNKNOWN;

    public static Mode of(@Nullable String value) {
        for (Mode mode : values()) {
            if (mode.name().equalsIgnoreCase(value)) {
                return mode;
            }
        }
        return UNKNOWN;
    }
}
