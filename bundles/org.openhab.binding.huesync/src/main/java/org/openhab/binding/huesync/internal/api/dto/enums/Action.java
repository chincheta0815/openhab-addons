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
 * Device action. The API reference lists no action, a software restart, and a firmware update; the additional
 * firmware-check value is not described in that reference.
 *
 * @author Rouven Weiler - Initial contribution
 */

@NonNullByDefault
public enum Action {
    NONE("none"),
    DOSOFTWARERESTART("doSoftwareRestart"),
    DOFIRMWAREUPDATE("doFirmwareUpdate"),
    CHECKFORFIRMWAREUPDATES("checkForFirmwareUpdate"),
    UNKNOWN("UNKNOWN");

    private final String enumValue;

    private Action(String value) {
        enumValue = value;
    }

    public static Action of(@Nullable String value) {
        for (Action candidate : values()) {
            if (candidate.enumValue.equals(value) || candidate.name().equals(value)) {
                return candidate;
            }
        }
        return UNKNOWN;
    }
}
