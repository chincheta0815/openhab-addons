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
 * Enum for the HDMI output 'type' property.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum HdmiOutputPortType {
    GENERIC,
    TV,
    MONITOR,
    BEAMER,
    SPEAKER,
    HDMISPLITTER,
    UNKNOWN;

    public static HdmiOutputPortType of(@Nullable String value) {
        for (HdmiOutputPortType candidate : values()) {
            if (candidate.name().equalsIgnoreCase(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
