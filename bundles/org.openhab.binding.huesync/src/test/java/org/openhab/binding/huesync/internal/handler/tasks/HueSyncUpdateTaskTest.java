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
package org.openhab.binding.huesync.internal.handler.tasks;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDevice;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDeviceDetailed;
import org.openhab.binding.huesync.internal.api.dto.enums.Action;
import org.openhab.binding.huesync.internal.api.dto.enums.ArcBypassMode;
import org.openhab.binding.huesync.internal.api.dto.enums.CecInputSwitch;
import org.openhab.binding.huesync.internal.api.dto.enums.CecPowerSave;
import org.openhab.binding.huesync.internal.api.dto.enums.CycleHdmiSource;
import org.openhab.binding.huesync.internal.api.dto.enums.CycleIntensity;
import org.openhab.binding.huesync.internal.api.dto.enums.CycleSyncMode;
import org.openhab.binding.huesync.internal.api.dto.enums.DeviceType;
import org.openhab.binding.huesync.internal.api.dto.enums.ForceDoviNative;
import org.openhab.binding.huesync.internal.api.dto.enums.HdmiInputPortType;
import org.openhab.binding.huesync.internal.api.dto.enums.HdmiOutputPortType;
import org.openhab.binding.huesync.internal.api.dto.enums.HdmiPortStatus;
import org.openhab.binding.huesync.internal.api.dto.enums.HdmiSource;
import org.openhab.binding.huesync.internal.api.dto.enums.HdrMode;
import org.openhab.binding.huesync.internal.api.dto.enums.HpdInputPortSwitch;
import org.openhab.binding.huesync.internal.api.dto.enums.HpdInputSwitch;
import org.openhab.binding.huesync.internal.api.dto.enums.Intensity;
import org.openhab.binding.huesync.internal.api.dto.enums.LastSyncMode;
import org.openhab.binding.huesync.internal.api.dto.enums.LedMode;
import org.openhab.binding.huesync.internal.api.dto.enums.LinkAutoSync;
import org.openhab.binding.huesync.internal.api.dto.enums.Mode;
import org.openhab.binding.huesync.internal.api.dto.enums.Palette;
import org.openhab.binding.huesync.internal.api.dto.enums.PushLink;
import org.openhab.binding.huesync.internal.api.dto.enums.SoloMode;
import org.openhab.binding.huesync.internal.api.dto.enums.ToggleSyncMode;
import org.openhab.binding.huesync.internal.api.dto.enums.UsbPowerSave;
import org.openhab.binding.huesync.internal.api.dto.enums.WifiState;
import org.openhab.binding.huesync.internal.api.dto.enums.WifiStrength;
import org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution;
import org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecutionMusic;
import org.openhab.binding.huesync.internal.api.dto.hdmi.HueSyncHdmi;
import org.openhab.binding.huesync.internal.connection.HueSyncConnection;
import org.openhab.binding.huesync.internal.connection.HueSyncDeviceConnection;
import org.openhab.binding.huesync.internal.types.HueSyncExceptionHandler;

/**
 * Regression tests for {@link HueSyncUpdateTask}.
 *
 * <p>
 * Verifies the exception-handling contract introduced by Issue #19079: the action consumer is
 * called only on complete success, and the exception handler is invoked on any fetch failure —
 * never the reverse.
 *
 * @author Patrik Gfeller - Initial contribution
 * @author Patrik Gfeller - Issue #19079, Regression tests
 * @author Rouven Weiler - Tests for enum conversion
 */
@NonNullByDefault
public class HueSyncUpdateTaskTest {

    @SuppressWarnings("null")
    private HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
    @SuppressWarnings("null")
    private HueSyncExceptionHandler exceptionHandler = mock(HueSyncExceptionHandler.class);

    private HueSyncDevice deviceInfo = new HueSyncDevice();

    @BeforeEach
    void setup() {
        deviceInfo = new HueSyncDevice();
        deviceInfo.name = "TestDevice";
        deviceInfo.deviceType = "HSB1";
        deviceInfo.uniqueId = "AABBCCDDEEFF";
    }

    @Test
    void runCallsActionWithFullResultOnSuccess() throws Exception {
        var deviceStatus = new HueSyncDeviceDetailed();
        var hdmiStatus = new HueSyncHdmi();
        var execution = new HueSyncExecution();

        when(connection.getDetailedDeviceInfo()).thenReturn(deviceStatus);
        when(connection.getHdmiInfo()).thenReturn(hdmiStatus);
        when(connection.getExecutionInfo()).thenReturn(execution);

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertThat(received.size(), is(1));
        assertThat(received.get(0).deviceStatus, sameInstance(deviceStatus));
        assertThat(received.get(0).hdmiStatus, sameInstance(hdmiStatus));
        assertThat(received.get(0).execution, sameInstance(execution));
        verifyNoInteractions(exceptionHandler);
    }

    @Test
    void runDoesNotCallActionWhenFirstFetchFails() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenThrow(new RuntimeException("timeout"));

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertTrue(received.isEmpty());
        verify(exceptionHandler).handle(any(Exception.class));
    }

    @Test
    void runDoesNotCallActionWhenSecondFetchFails() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenReturn(new HueSyncDeviceDetailed());
        when(connection.getHdmiInfo()).thenThrow(new RuntimeException("network error"));

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertTrue(received.isEmpty());
        verify(exceptionHandler).handle(any(Exception.class));
    }

    @Test
    void runDoesNotCallActionWhenThirdFetchFails() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenReturn(new HueSyncDeviceDetailed());
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenThrow(new RuntimeException("network error"));

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertTrue(received.isEmpty());
        verify(exceptionHandler).handle(any(Exception.class));
    }

    @Test
    void runCallsActionWithNullDeviceStatus() throws Exception {
        // getDetailedDeviceInfo() returns null — no exception, so the task still calls the consumer.
        // handleUpdate must then detect the null field and trigger the exception handler / recovery.
        when(connection.getDetailedDeviceInfo()).thenReturn(null);
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenReturn(new HueSyncExecution());

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertThat(received.size(), is(1));
        assertThat(received.get(0).deviceStatus, nullValue());
        assertThat(received.get(0).hdmiStatus, notNullValue());
        assertThat(received.get(0).execution, notNullValue());
        verifyNoInteractions(exceptionHandler);
    }

    @Test
    void runCallsActionWithNullHdmiStatus() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenReturn(new HueSyncDeviceDetailed());
        when(connection.getHdmiInfo()).thenReturn(null);
        when(connection.getExecutionInfo()).thenReturn(new HueSyncExecution());

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertThat(received.size(), is(1));
        assertThat(received.get(0).deviceStatus, notNullValue());
        assertThat(received.get(0).hdmiStatus, nullValue());
        assertThat(received.get(0).execution, notNullValue());
        verifyNoInteractions(exceptionHandler);
    }

    @Test
    void runCallsActionWithNullExecution() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenReturn(new HueSyncDeviceDetailed());
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenReturn(null);

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();

        assertThat(received.size(), is(1));
        assertThat(received.get(0).deviceStatus, notNullValue());
        assertThat(received.get(0).hdmiStatus, notNullValue());
        assertThat(received.get(0).execution, nullValue());
        verifyNoInteractions(exceptionHandler);
    }

    @Test
    void runCallsActionOnEachSuccessfulInvocation() throws Exception {
        when(connection.getDetailedDeviceInfo()).thenReturn(new HueSyncDeviceDetailed());
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenReturn(new HueSyncExecution());

        List<HueSyncUpdateTaskResult> received = new ArrayList<>();
        var task = new HueSyncUpdateTask(connection, deviceInfo, received::add, exceptionHandler);
        task.run();
        task.run();

        assertThat(received.size(), is(2));
        verifyNoInteractions(exceptionHandler);
    }

    @Test
    void futureSyncModeIsPreservedAndKnownModeRecovers() {
        HueSyncExecution execution = Objects.requireNonNull(HueSyncConnection.OBJECT_MAPPER
                .readValue("{\"mode\":\"futureMode\",\"syncActive\":true}", HueSyncExecution.class));

        assertEquals("futureMode", execution.getMode());
        assertNull(execution.getIntensity());

        execution.setMode("music");
        HueSyncExecutionMusic music = new HueSyncExecutionMusic();
        music.setIntensity("high");
        execution.music = music;
        assertEquals("high", execution.getIntensity());
    }

    @Test
    void futureMusicValuesArePreserved() {
        HueSyncExecution execution = Objects.requireNonNull(HueSyncConnection.OBJECT_MAPPER.readValue(
                "{\"mode\":\"music\",\"syncActive\":true,\"music\":{\"intensity\":\"futureIntensity\",\"palette\":\"futurePalette\"}}",
                HueSyncExecution.class));

        assertEquals("futureIntensity", execution.getIntensity());
        HueSyncExecutionMusic music = Objects.requireNonNull(execution.music);
        assertEquals("futurePalette", music.getPalette());
    }

    @Test
    void ambientModeIsRecognizedWithoutInventingIntensity() {
        HueSyncExecution execution = Objects.requireNonNull(HueSyncConnection.OBJECT_MAPPER
                .readValue("{\"mode\":\"ambient\",\"syncActive\":true}", HueSyncExecution.class));

        assertEquals("ambient", execution.getMode());
        assertNull(execution.getIntensity());
        assertEquals(Mode.AMBIENT, Mode.of("ambient"));
        assertEquals(LastSyncMode.AMBIENT, LastSyncMode.of("ambient"));
    }

    @Nested
    class EnumConversionTests {
        @Test
        void textEnumsRecognizeApiValues() {
            assertTextEnum(CycleHdmiSource.values(), CycleHdmiSource::of, CycleHdmiSource.UNKNOWN);
            assertTextEnum(CycleIntensity.values(), CycleIntensity::of, CycleIntensity.UNKNOWN);
            assertTextEnum(CycleSyncMode.values(), CycleSyncMode::of, CycleSyncMode.UNKNOWN);
            assertTextEnum(DeviceType.values(), DeviceType::of, DeviceType.UNKNOWN);
            assertTextEnum(HdmiInputPortType.values(), HdmiInputPortType::of, HdmiInputPortType.UNKNOWN);
            assertTextEnum(HdmiOutputPortType.values(), HdmiOutputPortType::of, HdmiOutputPortType.UNKNOWN);
            assertTextEnum(HdmiPortStatus.values(), HdmiPortStatus::of, HdmiPortStatus.UNKNOWN);
            assertTextEnum(HdmiSource.values(), HdmiSource::of, HdmiSource.UNKNOWN);
            assertTextEnum(Intensity.values(), Intensity::of, Intensity.UNKNOWN);
            assertTextEnum(LastSyncMode.values(), LastSyncMode::of, LastSyncMode.UNKNOWN);
            assertTextEnum(Mode.values(), Mode::of, Mode.UNKNOWN);
            assertTextEnum(PushLink.values(), PushLink::of, PushLink.UNKNOWN);
            assertTextEnum(ToggleSyncMode.values(), ToggleSyncMode::of, ToggleSyncMode.UNKNOWN);
            assertTextEnum(WifiState.values(), WifiState::of, WifiState.UNKNOWN);
        }

        @Test
        void codedEnumsRecognizeApiValuesAndDefaultAliases() {
            assertEquals(Action.NONE, Action.of("none"));
            assertEquals(Action.DOSOFTWARERESTART, Action.of("doSoftwareRestart"));
            assertEquals(Action.DOFIRMWAREUPDATE, Action.of("doFirmwareUpdate"));
            assertEquals(Action.CHECKFORFIRMWAREUPDATES, Action.of("checkForFirmwareUpdate"));
            assertEquals(Action.NONE, Action.of("NONE"));
            assertEquals(Action.UNKNOWN, Action.of("futureAction"));
            assertBinaryEnum(ArcBypassMode::of, ArcBypassMode.DISABLED, ArcBypassMode.ENABLED, ArcBypassMode.UNKNOWN);
            assertBinaryEnum(CecInputSwitch::of, CecInputSwitch.DISABLED, CecInputSwitch.ENABLED,
                    CecInputSwitch.UNKNOWN);
            assertBinaryEnum(CecPowerSave::of, CecPowerSave.DISABLED, CecPowerSave.ENABLED, CecPowerSave.UNKNOWN);
            assertBinaryEnum(ForceDoviNative::of, ForceDoviNative.DISABLED, ForceDoviNative.ENABLED,
                    ForceDoviNative.UNKNOWN);
            assertBinaryEnum(HpdInputPortSwitch::of, HpdInputPortSwitch.DISABLED, HpdInputPortSwitch.ENABLED,
                    HpdInputPortSwitch.UNKNOWN);
            assertBinaryEnum(HpdInputSwitch::of, HpdInputSwitch.DISABLED, HpdInputSwitch.ENABLED,
                    HpdInputSwitch.UNKNOWN);
            assertBinaryEnum(LinkAutoSync::of, LinkAutoSync.DISABLED, LinkAutoSync.ENABLED, LinkAutoSync.UNKNOWN);
            assertBinaryEnum(SoloMode::of, SoloMode.DISABLED, SoloMode.ENABLED, SoloMode.UNKNOWN);
            assertBinaryEnum(UsbPowerSave::of, UsbPowerSave.DISABLED, UsbPowerSave.ENABLED, UsbPowerSave.UNKNOWN);
            assertEquals(ArcBypassMode.DEFAULT, ArcBypassMode.of("DEFAULT"));
            assertEquals(HdrMode.DEFAULT, HdrMode.of("DEFAULT"));
            assertEquals(HdrMode.AUTO, HdrMode.of("0"));
            assertEquals(HdrMode.FORCESDR, HdrMode.of("1"));
            assertEquals(HdrMode.FORCEHDR, HdrMode.of("2"));
            assertEquals(HdrMode.UNKNOWN, HdrMode.of("3"));
            assertEquals(HdrMode.UNKNOWN, HdrMode.of(null));
            assertEquals(Palette.HAPPYENERGETIC, Palette.of("happyEnergetic"));
            assertEquals(Palette.HAPPYCALM, Palette.of("happyCalm"));
            assertEquals(Palette.MELANCHOLICCALM, Palette.of("melancholicCalm"));
            assertEquals(Palette.MELANCHOLICENERGETIC, Palette.of("melancholicEnergetic"));
            assertEquals(Palette.NEUTRAL, Palette.of("neutral"));
            assertEquals(Palette.UNKNOWN, Palette.of("futurePalette"));
            assertEquals(Palette.UNKNOWN, Palette.of(null));
            assertEquals(WifiStrength.NOTCONNECTED, WifiStrength.of("0"));
            assertEquals(WifiStrength.WEAK, WifiStrength.of("1"));
            assertEquals(WifiStrength.FAIR, WifiStrength.of("2"));
            assertEquals(WifiStrength.GOOD, WifiStrength.of("3"));
            assertEquals(WifiStrength.EXCELLENT, WifiStrength.of("4"));
            assertEquals(WifiStrength.UNKNOWN, WifiStrength.of("5"));
            assertEquals(WifiStrength.UNKNOWN, WifiStrength.of(null));
        }

        @Test
        void ledCodesMatchApi() {
            assertEquals(LedMode.OFF, LedMode.of("0"));
            assertEquals(LedMode.REGULAR, LedMode.of("1"));
            assertEquals(LedMode.DIMMED, LedMode.of("2"));
            assertEquals(LedMode.REGULAR, LedMode.of("REGULAR"));
            assertEquals(LedMode.UNKNOWN, LedMode.of("3"));
            assertEquals(LedMode.UNKNOWN, LedMode.of(null));
        }

        private <T extends Enum<T>> void assertTextEnum(T[] values, Function<@Nullable String, T> converter,
                T unknown) {
            for (T value : values) {
                assertEquals(value, converter.apply(value.name().toLowerCase(Locale.ROOT)));
            }
            assertEquals(unknown, converter.apply("futureValue"));
            assertEquals(unknown, converter.apply(null));
        }

        private <T> void assertBinaryEnum(Function<@Nullable String, T> converter, T disabled, T enabled, T unknown) {
            assertEquals(disabled, converter.apply("0"));
            assertEquals(enabled, converter.apply("1"));
            assertEquals(unknown, converter.apply("2"));
            assertEquals(unknown, converter.apply(null));
        }
    }
}
