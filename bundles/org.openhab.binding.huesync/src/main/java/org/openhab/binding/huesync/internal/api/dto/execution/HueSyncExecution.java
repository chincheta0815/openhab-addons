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
import org.openhab.binding.huesync.internal.api.dto.enums.Mode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Root object for execution resource
 * 
 * @author Patrik Gfeller - Initial Contribution
 * @author Rouven Weiler - Preserve unknown synchronization modes
 * 
 */
@NonNullByDefault
public class HueSyncExecution {
    private final Logger logger = LoggerFactory.getLogger(HueSyncExecution.class);

    private @Nullable String syncMode;

    public static final List<String> KNOWN_MODES = Collections
            .unmodifiableList(Arrays.asList("passthrough", "powersave", "video", "game", "music", "ambient"));

    /**
     * 
     * @return the device mode, including unrecognized values, or null if not provided
     */
    @JsonProperty("mode")
    public @Nullable String getMode() {
        return this.syncMode;
    }

    public void setMode(String mode) {
        if (Mode.of(mode) == Mode.UNKNOWN) {
            logger.debug("Device mode [{}] is not known by this version of the binding", mode);
        }

        this.syncMode = mode;
    }

    /**
     * Reports `false` in case of `powersave` or `passthrough` mode, and `true` in case of `video`, `game`, `music`,
     * or `ambient` mode.
     * When changed from false to true, it will start syncing in last used mode for current source.
     * When changed from true to false, will set passthrough mode.
     */
    public boolean syncActive;

    /**
     * Reports `false` in case of `powersave` mode, and true in case of `passthrough`, `video`, `game`, `music`, or
     * `ambient` mode.
     * When changed from false to true, it will set passthrough mode. When changed from `true` to `false`, will set
     * powersave mode.
     */
    public boolean hdmiActive;

    /**
     * Currently selected hdmi input: `input1`, `input2`, `input3,` `input4`
     */
    public @Nullable String hdmiSource;

    public @Nullable String hueTarget;
    public @Nullable String lastSyncMode;
    public @Nullable String preset;

    public static final List<String> KNOWN_INTENSITITES = Collections
            .unmodifiableList(Arrays.asList("subtle", "moderate", "high", "intense"));

    private @Nullable String intensity;

    /**
     *
     * @return the current intensity, or null if it cannot be determined for the current mode
     */
    @JsonProperty("intensity")
    public @Nullable String getIntensity() {
        if (this.syncActive) {
            var mode = this.syncMode;
            if (mode == null) {
                throw new IllegalStateException("Missing sync mode");
            }
            this.intensity = switch (Mode.of(mode)) {
                case GAME -> {
                    @Nullable
                    HueSyncExecutionGame execution = game;
                    if (execution == null) {
                        throw new IllegalStateException("Game execution data is missing");
                    }
                    yield execution.getIntensity();
                }
                case MUSIC -> {
                    @Nullable
                    HueSyncExecutionMusic execution = music;
                    if (execution == null) {
                        throw new IllegalStateException("Music execution data is missing");
                    }
                    yield execution.getIntensity();
                }
                case VIDEO -> {
                    @Nullable
                    HueSyncExecutionVideo execution = video;
                    if (execution == null) {
                        throw new IllegalStateException("Video execution data is missing");
                    }
                    yield execution.getIntensity();
                }
                case POWERSAVE, PASSTHROUGH ->
                    throw new IllegalStateException("Invalid or missing sync mode: " + this.syncMode);
                case AMBIENT, UNKNOWN -> null;
            };
            return this.intensity;
        } else {
            return "not synching";
        }
    }

    /**
     * brightness:
     * - Get, Put
     * - number, uint
     * - 0 ... 200 (100 = no brightness reduction/boost compared to input, 0 = max reduction, 200 = max boost)
     */
    private int brightness;

    /**
     *
     * @return 0 ... 200 (100 = no brightness reduction/boost compared to input, 0 = max reduction, 200 = max boost)
     */
    @JsonProperty("brightness")
    public int getBrightness() {
        return this.brightness;
    }

    /**
     *
     * @return 0 ... 100 (100 = no brightness reduction/boost compared to input, 0 = max reduction, 100 = max boost)
     */
    public int getBrightnessDimmer() {
        return (int) Math.round(this.brightness / 2.0);
    }

    public @Nullable HueSyncExecutionVideo video;
    public @Nullable HueSyncExecutionGame game;
    public @Nullable HueSyncExecutionMusic music;
}
