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
 * HDR PQ compensation during synchronization on the Sync Box 4K. The default is automatic mode (0); SDR and HDR can
 * also be forced with values 1 and 2, respectively.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum HdrMode {
    DEFAULT("0"),
    AUTO("0"),
    FORCESDR("1"),
    FORCEHDR("2"),
    UNKNOWN("-1");

    private final String enumValue;

    private HdrMode(String value) {
        enumValue = value;
    }

    public static HdrMode of(@Nullable String value) {
        if (DEFAULT.name().equals(value)) {
            return DEFAULT;
        }
        for (HdrMode candidate : values()) {
            if (candidate != DEFAULT && (candidate.enumValue.equals(value) || candidate.name().equals(value))) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
