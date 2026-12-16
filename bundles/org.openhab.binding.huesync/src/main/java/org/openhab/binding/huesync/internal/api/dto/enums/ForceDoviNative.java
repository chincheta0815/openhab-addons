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
 * Forces native Dolby Vision when supported by the TV. Disabled is 0 and enabled is 1; the API documents this setting
 * for the Sync Box 4K only.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum ForceDoviNative {
    DISABLED("0"),
    ENABLED("1"),
    UNKNOWN("-1");

    private final String enumValue;

    private ForceDoviNative(String value) {
        enumValue = value;
    }

    public static ForceDoviNative of(@Nullable String value) {
        for (ForceDoviNative candidate : values()) {
            if (candidate.enumValue.equals(value) || candidate.name().equals(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
