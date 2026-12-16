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
 * Wi-Fi signal strength reported as 0 when disconnected and 1 through 4 for weak, fair, good, and excellent signal.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum WifiStrength {
    NOTCONNECTED("0"),
    WEAK("1"),
    FAIR("2"),
    GOOD("3"),
    EXCELLENT("4"),
    UNKNOWN("-1");

    private final String enumValue;

    private WifiStrength(String value) {
        enumValue = value;
    }

    public static WifiStrength of(@Nullable String value) {
        for (WifiStrength candidate : values()) {
            if (candidate.enumValue.equals(value) || candidate.name().equals(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
