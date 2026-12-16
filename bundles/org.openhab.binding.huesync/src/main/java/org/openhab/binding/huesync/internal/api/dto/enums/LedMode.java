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
 * LED behavior: regular (1), off (0), or dimmed outside synchronization and off during synchronization (2).
 *
 * @author Rouven Weiler - Initial contribution
 * @see org.openhab.binding.huesync.internal.api.dto.device.HueSyncDeviceDetailed#ledMode
 */

@NonNullByDefault
public enum LedMode {
    REGULAR("1"),
    OFF("0"),
    DIMMED("2"),
    UNKNOWN("-1");

    private final String enumValue;

    private LedMode(String value) {
        enumValue = value;
    }

    public static LedMode of(@Nullable String value) {
        for (LedMode candidate : values()) {
            if (candidate.enumValue.equals(value) || candidate.name().equals(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
