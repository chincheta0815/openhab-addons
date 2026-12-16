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
 * Automatic power saving when USB power drops from 5 V to 0 V. Disabled is 0, enabled is 1, and the documented default
 * is enabled.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum UsbPowerSave {
    DEFAULT("1"),
    DISABLED("0"),
    ENABLED("1"),
    UNKNOWN("-1");

    private final String enumValue;

    private UsbPowerSave(String value) {
        enumValue = value;
    }

    public static UsbPowerSave of(@Nullable String value) {
        if (DEFAULT.name().equals(value)) {
            return DEFAULT;
        }
        for (UsbPowerSave candidate : values()) {
            if (candidate != DEFAULT && (candidate.enumValue.equals(value) || candidate.name().equals(value))) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
