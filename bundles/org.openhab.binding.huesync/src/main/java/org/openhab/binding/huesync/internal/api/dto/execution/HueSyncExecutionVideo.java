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
package org.openhab.binding.huesync.internal.api.dto.execution;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 
 * @author Patrik Gfeller - Initial Contribution
 * 
 */
@NonNullByDefault
public class HueSyncExecutionVideo {
    private final Logger logger = LoggerFactory.getLogger(HueSyncExecutionVideo.class);

    public static final List<String> KNOWN_INTENSITITES = Collections
            .unmodifiableList(Arrays.asList("subtle", "moderate", "high", "intense"));

    private @Nullable String intensity;

    /**
     * 
     * @return subtle, moderate, high, intense
     */
    @JsonProperty("intensity")
    public @Nullable String getIntensity() {
        return this.intensity;
    }

    /**
     * 
     * Reports 'true' if background lighting is enabled, 'false' otherwise
     * When changed from false to true, the background lighting will be enabled and the lights will be set to a default
     * color palette. When changed from true to false, the background lighting will be disabled and the lights will be
     * set to a default color palette.
     */
    private boolean backgroundLighting;

    /**
     * 
     * @return true, false
     */
    @JsonProperty("backgroundLighting")
    public boolean getBackgroundLighting() {
        return this.backgroundLighting;
    }
}
