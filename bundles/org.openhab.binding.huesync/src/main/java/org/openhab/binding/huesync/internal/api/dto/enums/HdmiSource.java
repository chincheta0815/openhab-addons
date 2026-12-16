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
 * HDMI input selected as the current source for the Sync Box execution.
 *
 * @author Rouven Weiler - Initial contribution
 * @see org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution#hdmiSource
 */

@NonNullByDefault
public enum HdmiSource {
    INPUT1,
    INPUT2,
    INPUT3,
    INPUT4,
    UNKNOWN;

    public static HdmiSource of(@Nullable String value) {
        for (HdmiSource candidate : values()) {
            if (candidate.name().equalsIgnoreCase(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
