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
 * Per-input automatic switching when the source sends a CEC active-source message. Disabled is 0, enabled is 1,
 * and the documented default is enabled.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum CecInputSwitch {
    DEFAULT("1"),
    DISABLED("0"),
    ENABLED("1"),
    UNKNOWN("-1");

    private final String enumValue;

    private CecInputSwitch(String value) {
        enumValue = value;
    }

    public static CecInputSwitch of(@Nullable String value) {
        if (DEFAULT.name().equals(value)) {
            return DEFAULT;
        }
        for (CecInputSwitch candidate : values()) {
            if (candidate != DEFAULT && (candidate.enumValue.equals(value) || candidate.name().equals(value))) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
