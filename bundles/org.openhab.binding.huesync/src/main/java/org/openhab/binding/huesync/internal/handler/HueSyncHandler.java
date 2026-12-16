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
package org.openhab.binding.huesync.internal.handler;

import java.security.cert.CertificateException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.HttpResponseException;
import org.eclipse.jetty.http.HttpStatus;
import org.openhab.binding.huesync.internal.HdmiChannels;
import org.openhab.binding.huesync.internal.HueSyncConstants;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDevice;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDeviceDetailed;
import org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution;
import org.openhab.binding.huesync.internal.api.dto.hdmi.HueSyncHdmi;
import org.openhab.binding.huesync.internal.api.dto.hdmi.HueSyncHdmiConnectionInfo;
import org.openhab.binding.huesync.internal.api.dto.registration.HueSyncRegistration;
import org.openhab.binding.huesync.internal.config.HueSyncConfiguration;
import org.openhab.binding.huesync.internal.connection.HueSyncConnection;
import org.openhab.binding.huesync.internal.connection.HueSyncDeviceConnection;
import org.openhab.binding.huesync.internal.exceptions.HueSyncApiException;
import org.openhab.binding.huesync.internal.exceptions.HueSyncConnectionException;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncConnectionTask;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncRegistrationTask;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncUpdateTask;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncUpdateTaskResult;
import org.openhab.binding.huesync.internal.types.HueSyncExceptionHandler;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.io.net.http.HttpClientFactory;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.PercentType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.thing.binding.builder.ThingStatusInfoBuilder;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.State;
import org.openhab.core.types.UnDefType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.node.ObjectNode;

/**
 * The {@link HueSyncHandler} is responsible for handling commands, which are sent to one of the
 * channels.
 *
 * @author Patrik Gfeller - Initial contribution
 * @author Patrik Gfeller - Issue #18376, Exception message is not resolved using language resource strings
 * @author Patrik Gfeller - Issue #19079, Fix/improve log message and exception handling
 * @author Holger Friedrich - Fix reconnect loop and connection leaks
 * @author Rouven Weiler - Coordinate asynchronous device commands and updates
 */
@NonNullByDefault
public class HueSyncHandler extends BaseThingHandler {

    /**
     * @author Patrik Gfeller - Initial contribution, Issue #18376
     */
    public static class TASKS {
        public static final String CONNECT = "Connect";
        public static final String REGISTER = "Registration";
        public static final String POLL = "Update";

        public static Map<String, Integer> delays = Map.ofEntries(Map.entry(TASKS.CONNECT, 0),
                Map.entry(TASKS.REGISTER, 5), Map.entry(TASKS.POLL, 10));
        public static Map<String, Integer> intervals = Map.ofEntries(Map.entry(TASKS.CONNECT, 10),
                Map.entry(TASKS.REGISTER, 1), Map.entry(TASKS.POLL, 10));
    }

    /**
     * Exception handler implementation
     *
     * @author Patrik Gfeller - Initial contribution
     * @author Patrik Gfeller - Issue #18062, improve connection exception handling.
     * @author Patrik Gfeller - Issue #18376, Exception message is not resolved using language resource strings
     */
    private class ExceptionHandler implements HueSyncExceptionHandler {
        private final HueSyncHandler handler;

        private ExceptionHandler(HueSyncHandler handler) {
            this.handler = handler;
        }

        @Override
        public void handle(Exception exception) {
            if (disposed) {
                return;
            }

            invalidateUpdates();
            ThingStatusDetail detail = exception instanceof CertificateException ? ThingStatusDetail.CONFIGURATION_ERROR
                    : ThingStatusDetail.COMMUNICATION_ERROR;
            String description = exception.getLocalizedMessage();

            HttpResponseException httpResponseException = null;

            if (exception instanceof HueSyncConnectionException connectionException
                    && connectionException.getInnerException() instanceof HttpResponseException responseException) {
                httpResponseException = responseException;
            }
            if (exception instanceof HttpResponseException responseException) {
                httpResponseException = responseException;
            }

            if (httpResponseException != null) {
                detail = getThingStatusDetail(httpResponseException);
            }

            ThingStatusInfo statusInfo = new ThingStatusInfo(ThingStatus.OFFLINE, detail, description);
            this.handler.thing.setStatusInfo(statusInfo);

            if (detail == ThingStatusDetail.AUTHORIZATION_PENDING && tasks.containsKey(TASKS.REGISTER)) {
                return;
            }
            // The connect task retries at its own interval; restarting it would retry without delay
            if (isTaskActive(TASKS.CONNECT)) {
                return;
            }
            scheduler.execute(initializeHandler());
        }

        private ThingStatusDetail getThingStatusDetail(HttpResponseException innerException) {
            ThingStatusDetail detail;
            switch (innerException.getResponse().getStatus()) {
                case HttpStatus.BAD_REQUEST_400 -> {
                    detail = tasks.containsKey(TASKS.REGISTER) ? ThingStatusDetail.AUTHORIZATION_PENDING
                            : ThingStatusDetail.CONFIGURATION_ERROR;
                }
                case HttpStatus.UNAUTHORIZED_401 -> {
                    detail = ThingStatusDetail.CONFIGURATION_ERROR;
                }
                default -> {
                    detail = ThingStatusDetail.COMMUNICATION_ERROR;
                }
            }
            return detail;
        }
    }

    private static final String PROPERTY_API_VERSION = "apiVersion";
    private static final int MAX_PENDING_COMMANDS = 64;

    private record PendingCommand(HueSyncDeviceConnection connection, long generation, @Nullable String deviceName,
            @Nullable ObjectNode executionPayload) {
    }

    record ChannelState(String channel, State state) {
    }

    static final class StateConverter {
        static List<ChannelState> executionStates(HueSyncExecution executionStatus) {
            List<ChannelState> states = new ArrayList<>();
            var mode = executionStatus.getMode();
            if (mode != null) {
                states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MODE, new StringType(mode)));
                states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.POWER,
                        executionStatus.hdmiActive ? OnOffType.ON : OnOffType.OFF));
            }
            var executionIntensity = executionStatus.getIntensity();
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.INTENSITY,
                    executionIntensity != null ? new StringType(executionIntensity) : UnDefType.UNDEF));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.SYNCACTIVE,
                    executionStatus.syncActive ? OnOffType.ON : OnOffType.OFF));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.HDMIACTIVE,
                    executionStatus.hdmiActive ? OnOffType.ON : OnOffType.OFF));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.HDMISOURCE,
                    new StringType(executionStatus.hdmiSource)));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS,
                    new DecimalType(executionStatus.getBrightness())));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER,
                    executionStatus.syncActive ? OnOffType.ON : OnOffType.OFF));
            states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER,
                    new PercentType(executionStatus.getBrightnessDimmer())));

            var game = executionStatus.game;
            if (game != null) {
                var intensity = game.getIntensity();
                if (intensity != null) {
                    states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.GAME.INTENSITY,
                            new StringType(intensity)));
                }
                states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.GAME.BACKGROUNDLIGHTING,
                        game.getBackgroundLighting() ? OnOffType.ON : OnOffType.OFF));
            }

            var music = executionStatus.music;
            if (music != null) {
                var intensity = music.getIntensity();
                if (intensity != null) {
                    states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.INTENSITY,
                            new StringType(intensity)));
                }
                var palette = music.getPalette();
                if (palette != null) {
                    states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.PALETTE,
                            new StringType(palette)));
                }
            }

            var video = executionStatus.video;
            if (video != null) {
                var intensity = video.getIntensity();
                if (intensity != null) {
                    states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.INTENSITY,
                            new StringType(intensity)));
                }
                states.add(new ChannelState(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.BACKGROUNDLIGHTING,
                        video.getBackgroundLighting() ? OnOffType.ON : OnOffType.OFF));
            }
            return states;
        }
    }

    private final ExceptionHandler exceptionHandler;
    private final Logger logger = LoggerFactory.getLogger(HueSyncHandler.class);

    Map<String, @Nullable ScheduledFuture<?>> tasks = new HashMap<>();

    private @Nullable HueSyncDevice deviceInfo = null;
    private @Nullable HueSyncDeviceConnection connection = null;
    private volatile boolean disposed = false;
    private long updateGeneration;
    private long commandRevision;
    private boolean updateRunning;
    private boolean updatePending;
    private final Deque<PendingCommand> pendingCommands = new ArrayDeque<>();
    private boolean commandWorkerRunning;
    private boolean commandInFlight;
    private @Nullable CompletableFuture<Boolean> activeCommandFuture;

    private final HttpClient httpClient;

    public HueSyncHandler(Thing thing, HttpClientFactory httpClientFactory) {
        super(thing);

        this.exceptionHandler = new ExceptionHandler(this);
        this.httpClient = httpClientFactory.getCommonHttpClient();
    }

    // #region private
    private synchronized Runnable initializeHandler() {
        long generation = updateGeneration;
        return () -> {
            synchronized (this) {
                if (!disposed && generation == updateGeneration) {
                    this.stopTasks();
                    this.startTasks();
                }
            }
        };
    }

    private @Nullable ScheduledFuture<?> executeTask(Runnable task, long initialDelay, long interval) {
        return scheduler.scheduleWithFixedDelay(task, initialDelay, interval, TimeUnit.SECONDS);
    }

    private synchronized void startTasks() {
        if (this.disposed) {
            return;
        }

        HueSyncConfiguration configuration = getHueSyncConfiguration();
        if (!configuration.hasValidDeviceId()) {
            updateStatus(ThingStatusDetail.CONFIGURATION_ERROR, "@text/connection.invalid-device-id");
            return;
        }

        var localConnection = this.connection;
        String taskId = TASKS.POLL;

        if (localConnection == null) {
            taskId = TASKS.CONNECT;
        } else if (!localConnection.isRegistered()) {
            taskId = TASKS.REGISTER;
        }

        Runnable task = null;

        long delay = Objects.requireNonNull(TASKS.delays.get(taskId));
        long interval = Objects.requireNonNull(TASKS.intervals.get(taskId));

        this.logger.trace("startTasks - [{}, delay: {}s, interval: {}s]", taskId, delay, interval);

        long generation = updateGeneration;
        switch (taskId) {
            case TASKS.CONNECT -> {
                task = new HueSyncConnectionTask(this, this.httpClient,
                        instance -> handleConnection(generation, instance),
                        exception -> handleTaskException(generation, null, exception));
                break;
            }
            case TASKS.POLL -> {
                ThingStatusInfo statusInfo = ThingStatusInfoBuilder.create(ThingStatus.ONLINE).build();
                this.thing.setStatusInfo(statusInfo);

                interval = configuration.statusUpdateInterval;

                task = () -> requestUpdate(generation, false);
                break;
            }
            case TASKS.REGISTER -> {
                HueSyncDeviceConnection registrationConnection = Objects.requireNonNull(localConnection, "connection");
                task = new HueSyncRegistrationTask(registrationConnection,
                        Objects.requireNonNull(this.deviceInfo, "deviceInfo"), this.getHueSyncConfiguration(),
                        registration -> handleRegistration(generation, registrationConnection, registration),
                        exception -> handleTaskException(generation, registrationConnection, exception));
                break;
            }
        }

        if (task != null) {
            logger.debug("Starting task [{}]", taskId);
            this.tasks.put(taskId, this.executeTask(task, delay, interval));
        }
    }

    private synchronized void stopTasks() {
        logger.debug("Stopping {} task(s): {}", this.tasks.values().size(), String.join(",", this.tasks.keySet()));

        invalidateUpdates();
        this.tasks.values().forEach(task -> this.stopTask(task));
        this.tasks.clear();
    }

    private synchronized void invalidateUpdates() {
        updateGeneration++;
        updateRunning = false;
        updatePending = false;
        pendingCommands.clear();
        CompletableFuture<Boolean> future = activeCommandFuture;
        if (future != null && !future.isDone()) {
            try {
                scheduler.execute(() -> future.cancel(true));
            } catch (RejectedExecutionException exception) {
                future.cancel(true);
            }
        }
    }

    private void runCommands() {
        PendingCommand pending;
        synchronized (this) {
            while (true) {
                if (disposed || pendingCommands.isEmpty()) {
                    commandWorkerRunning = false;
                    return;
                }
                pending = pendingCommands.removeFirst();
                if (isCurrentCommand(pending)) {
                    commandRevision++;
                    commandInFlight = true;
                    break;
                }
            }
        }

        CompletableFuture<Boolean> future;
        try {
            String name = pending.deviceName();
            future = name != null ? pending.connection().updateDeviceName(name)
                    : pending.connection().updateExecution(Objects.requireNonNull(pending.executionPayload()));
        } catch (RuntimeException exception) {
            completeCommand(pending, null, exception);
            return;
        }
        boolean stale;
        synchronized (this) {
            activeCommandFuture = future;
            stale = !isCurrentCommand(pending);
        }
        PendingCommand activeCommand = pending;
        future.whenComplete((success, failure) -> completeCommand(activeCommand, success, failure));
        if (stale) {
            future.cancel(true);
        }
    }

    private synchronized void completeCommand(PendingCommand pending, @Nullable Boolean success,
            @Nullable Throwable failure) {
        activeCommandFuture = null;
        commandInFlight = false;
        try {
            if (isCurrentCommand(pending)) {
                Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                        ? failure.getCause()
                        : failure;
                if (cause instanceof HueSyncConnectionException exception) {
                    exceptionHandler.handle(exception);
                } else if (cause != null) {
                    logger.warn("Unexpected error while processing Hue Sync commands", cause);
                } else if (Boolean.TRUE.equals(success)) {
                    commandRevision++;
                    requestUpdate(pending.generation(), true);
                }
            }
        } catch (RuntimeException exception) {
            logger.warn("Unexpected error while completing a Hue Sync command", exception);
        } finally {
            commandWorkerRunning = false;
            if (!disposed && !pendingCommands.isEmpty()) {
                scheduleCommandWorker();
            }
        }
    }

    private void scheduleCommandWorker() {
        if (commandWorkerRunning) {
            return;
        }
        commandWorkerRunning = true;
        try {
            scheduler.execute(this::runCommands);
        } catch (RejectedExecutionException exception) {
            commandWorkerRunning = false;
            pendingCommands.clear();
            logger.debug("Unable to schedule commands for {}", thing.getUID(), exception);
        }
    }

    private boolean isCurrentCommand(PendingCommand pending) {
        return !disposed && pending.generation() == updateGeneration
                && Objects.equals(pending.connection(), connection);
    }

    private synchronized void stopTask(@Nullable ScheduledFuture<?> task) {
        if (task == null || task.isCancelled() || task.isDone()) {
            return;
        }

        task.cancel(true);
    }

    private synchronized boolean isTaskActive(String taskId) {
        var task = this.tasks.get(taskId);
        return task != null && !task.isDone();
    }

    private synchronized void requestUpdate(long generation, boolean afterCommand) {
        if (disposed || generation != updateGeneration || connection == null || deviceInfo == null) {
            return;
        }
        if (updateRunning) {
            updatePending |= afterCommand;
            return;
        }
        updateRunning = true;
        try {
            scheduler.execute(() -> runUpdates(generation));
        } catch (RejectedExecutionException exception) {
            updateRunning = false;
            logger.debug("Unable to schedule update for {}", thing.getUID(), exception);
        }
    }

    private void runUpdates(long generation) {
        while (true) {
            HueSyncDeviceConnection localConnection;
            HueSyncDevice localDeviceInfo;
            long revision;
            synchronized (this) {
                if (disposed || generation != updateGeneration || connection == null || deviceInfo == null) {
                    return;
                }
                localConnection = Objects.requireNonNull(connection);
                localDeviceInfo = Objects.requireNonNull(deviceInfo);
                revision = commandRevision;
                updatePending = false;
            }

            new HueSyncUpdateTask(localConnection, localDeviceInfo,
                    result -> acceptUpdate(generation, revision, result),
                    exception -> acceptUpdateException(generation, revision, exception)).run();

            synchronized (this) {
                if (disposed || generation != updateGeneration) {
                    return;
                }
                if (!updatePending) {
                    updateRunning = false;
                    return;
                }
            }
        }
    }

    private synchronized void acceptUpdate(long generation, long revision, HueSyncUpdateTaskResult result) {
        if (!disposed && !commandInFlight && generation == updateGeneration && revision == commandRevision) {
            handleUpdate(result);
        }
    }

    private synchronized void acceptUpdateException(long generation, long revision, Exception exception) {
        if (!disposed && generation == updateGeneration && revision == commandRevision) {
            exceptionHandler.handle(exception);
        }
    }

    private void handleUpdate(HueSyncUpdateTaskResult dto) {
        var deviceStatus = dto.deviceStatus;
        var hdmiStatus = dto.hdmiStatus;
        var execution = dto.execution;

        if (deviceStatus == null || hdmiStatus == null || execution == null) {
            logger.warn("HueSync update skipped for {}: deviceStatus={}, hdmiStatus={}, execution={}",
                    this.thing.getUID(), deviceStatus, hdmiStatus, execution);
            this.exceptionHandler.handle(new HueSyncConnectionException("Device returned incomplete update data"));
            return;
        }

        this.updateDeviceInformation(deviceStatus);
        this.updateFirmwareInformation(deviceStatus);
        this.updateHdmiInformation(hdmiStatus);
        this.updateExecutionInformation(execution);
    }

    private void updateHdmiInformation(HueSyncHdmi hdmiStatus) {
        updateHdmiStatus(HueSyncConstants.CHANNELS.HDMI.IN_1, hdmiStatus.input1);
        updateHdmiStatus(HueSyncConstants.CHANNELS.HDMI.IN_2, hdmiStatus.input2);
        updateHdmiStatus(HueSyncConstants.CHANNELS.HDMI.IN_3, hdmiStatus.input3);
        updateHdmiStatus(HueSyncConstants.CHANNELS.HDMI.IN_4, hdmiStatus.input4);

        updateHdmiStatus(HueSyncConstants.CHANNELS.HDMI.OUT, hdmiStatus.output);
    }

    private void updateHdmiStatus(HdmiChannels channels, @Nullable HueSyncHdmiConnectionInfo hdmiStatusInfo) {
        if (hdmiStatusInfo != null) {
            this.updateState(channels.name, new StringType(hdmiStatusInfo.name));
            this.updateState(channels.type, new StringType(hdmiStatusInfo.type));
            this.updateState(channels.mode, new StringType(hdmiStatusInfo.lastSyncMode));
            this.updateState(channels.status, new StringType(hdmiStatusInfo.status));
        }
    }

    private void updateDeviceInformation(HueSyncDeviceDetailed deviceStatus) {
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.NAME, new StringType(deviceStatus.name));
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.TYPE, new StringType(deviceStatus.deviceType));
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.UNIQUEID, new StringType(deviceStatus.uniqueId));
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.APILEVEL,
                new StringType(String.valueOf(deviceStatus.apiLevel)));
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.WIFISTATE,
                new StringType(deviceStatus.wifiState));
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.IPADDRESS,
                new StringType(deviceStatus.ipAddress));
    }

    private void updateFirmwareInformation(HueSyncDeviceDetailed deviceStatus) {
        State firmwareState = new StringType(deviceStatus.firmwareVersion);
        State firmwareAvailableState = new StringType(
                deviceStatus.updatableFirmwareVersion != null ? deviceStatus.updatableFirmwareVersion
                        : deviceStatus.firmwareVersion);

        setProperty(Thing.PROPERTY_FIRMWARE_VERSION, deviceStatus.firmwareVersion);
        setProperty(HueSyncHandler.PROPERTY_API_VERSION, String.valueOf(deviceStatus.apiLevel));

        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.FIRMWARE, firmwareState);
        this.updateState(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.FIRMWARE_AVAILABLE, firmwareAvailableState);
    }

    private void updateExecutionInformation(HueSyncExecution executionStatus) {
        for (ChannelState channelState : StateConverter.executionStates(executionStatus)) {
            updateState(channelState.channel(), channelState.state());
        }
    }

    private void handleConnection(long generation, HueSyncDeviceConnection connectionInstance) {
        boolean accepted = false;
        try {
            synchronized (this) {
                if (disposed || generation != updateGeneration || connection != null) {
                    return;
                }
            }
            var information = Optional.ofNullable(connectionInstance.getDeviceInfo());
            HueSyncDevice compatibleDevice = checkCompatibility(information);

            synchronized (this) {
                if (!disposed && generation == updateGeneration && connection == null) {
                    deviceInfo = compatibleDevice;
                    connection = connectionInstance;
                    accepted = true;
                    scheduler.execute(initializeHandler());
                }
            }
        } catch (Exception e) {
            synchronized (this) {
                if (!disposed && generation == updateGeneration && (connection == null || accepted)) {
                    exceptionHandler.handle(e);
                }
            }
        } finally {
            if (!accepted) {
                connectionInstance.dispose();
            }
        }
    }

    private synchronized void handleRegistration(long generation, HueSyncDeviceConnection registrationConnection,
            HueSyncRegistration registration) {
        if (disposed || generation != updateGeneration || !Objects.equals(connection, registrationConnection)) {
            return;
        }
        setProperty(HueSyncConstants.REGISTRATION_ID, registration.registrationId);

        if ((!Objects.equals(this.getHueSyncConfiguration().apiAccessToken, registration.accessToken))
                && (!Objects.equals(this.getHueSyncConfiguration().registrationId, registration.registrationId))) {
            Configuration configuration = this.editConfiguration();

            configuration.put(HueSyncConstants.REGISTRATION_ID, registration.registrationId);
            configuration.put(HueSyncConstants.API_TOKEN, registration.accessToken);

            this.updateConfiguration(configuration);
        }

        scheduler.execute(initializeHandler());
    }

    private synchronized void handleTaskException(long generation, @Nullable HueSyncDeviceConnection source,
            Exception exception) {
        if (!disposed && generation == updateGeneration && (source == null || Objects.equals(connection, source))) {
            exceptionHandler.handle(exception);
        }
    }

    private HueSyncDevice checkCompatibility(Optional<HueSyncDevice> deviceInfo) throws HueSyncApiException {
        try {
            HueSyncDevice deviceInformation = deviceInfo.orElseThrow();

            if (deviceInformation.apiLevel < HueSyncConstants.MINIMAL_API_VERSION) {
                throw new HueSyncApiException("@text/api.minimal-version");
            }

            return deviceInformation;
        } catch (NoSuchElementException e) {
            throw new HueSyncApiException("@text/api.communication-problem");
        }
    }

    private void setProperty(String key, @Nullable String value) {
        if (value == null) {
            return;
        }
        Map<String, String> properties = this.editProperties();
        String currentValue = properties.get(key);
        if (!value.equals(currentValue)) {
            saveProperty(key, value, properties);
        }
    }

    private void saveProperty(String key, String value, Map<String, String> properties) {
        properties.put(key, value);
        this.updateProperties(properties);
    }

    private HueSyncConfiguration getHueSyncConfiguration() {
        return this.getConfigAs(HueSyncConfiguration.class);
    }

    private static final class CommandConverter {
        private static @Nullable ObjectNode executionPayload(String channelId, Command command) {
            if (HueSyncConstants.CHANNELS.EXECUTION.POWER.equals(channelId)) {
                if (!(command instanceof OnOffType)) {
                    return null;
                }
                command = new StringType(command == OnOffType.ON ? "passthrough" : "powersave");
            } else if (HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER.equals(channelId)) {
                if (command instanceof PercentType percent) {
                    command = new QuantityType<>(percent.intValue() * 2, Units.ONE);
                } else if (!(command instanceof OnOffType)) {
                    return null;
                }
            }

            String[] path = switch (channelId) {
                case HueSyncConstants.CHANNELS.EXECUTION.POWER, HueSyncConstants.CHANNELS.EXECUTION.MODE ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.MODE };
                case HueSyncConstants.CHANNELS.EXECUTION.SYNCACTIVE ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.SYNCACTIVE };
                case HueSyncConstants.CHANNELS.EXECUTION.INTENSITY ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.INTENSITY };
                case HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.BRIGHTNESS };
                case HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER ->
                    new String[] { command instanceof OnOffType ? HueSyncConstants.JSON.EXECUTION.SYNCACTIVE
                            : HueSyncConstants.JSON.EXECUTION.BRIGHTNESS };
                case HueSyncConstants.CHANNELS.EXECUTION.HDMIACTIVE ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.HDMIACTIVE };
                case HueSyncConstants.CHANNELS.EXECUTION.HDMISOURCE ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.HDMISOURCE };
                case HueSyncConstants.CHANNELS.EXECUTION.GAME.INTENSITY -> new String[] {
                        HueSyncConstants.JSON.EXECUTION.GAME.ROOT, HueSyncConstants.JSON.EXECUTION.GAME.INTENSITY };
                case HueSyncConstants.CHANNELS.EXECUTION.GAME.BACKGROUNDLIGHTING ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.GAME.ROOT,
                            HueSyncConstants.JSON.EXECUTION.GAME.BACKGROUNDLIGHTING };
                case HueSyncConstants.CHANNELS.EXECUTION.MUSIC.INTENSITY -> new String[] {
                        HueSyncConstants.JSON.EXECUTION.MUSIC.ROOT, HueSyncConstants.JSON.EXECUTION.MUSIC.INTENSITY };
                case HueSyncConstants.CHANNELS.EXECUTION.MUSIC.PALETTE -> new String[] {
                        HueSyncConstants.JSON.EXECUTION.MUSIC.ROOT, HueSyncConstants.JSON.EXECUTION.MUSIC.PALETTE };
                case HueSyncConstants.CHANNELS.EXECUTION.VIDEO.INTENSITY -> new String[] {
                        HueSyncConstants.JSON.EXECUTION.VIDEO.ROOT, HueSyncConstants.JSON.EXECUTION.VIDEO.INTENSITY };
                case HueSyncConstants.CHANNELS.EXECUTION.VIDEO.BACKGROUNDLIGHTING ->
                    new String[] { HueSyncConstants.JSON.EXECUTION.VIDEO.ROOT,
                            HueSyncConstants.JSON.EXECUTION.VIDEO.BACKGROUNDLIGHTING };
                default -> null;
            };
            if (path == null) {
                return null;
            }
            ObjectNode payload = HueSyncConnection.OBJECT_MAPPER.createObjectNode();
            ObjectNode target = path.length == 1 ? payload : payload.putObject(path[0]);
            String property = path[path.length - 1];
            if (command instanceof QuantityType<?> quantity) {
                target.put(property, quantity.intValue());
            } else if (command instanceof OnOffType) {
                target.put(property, command == OnOffType.ON);
            } else if (command instanceof StringType) {
                target.put(property, command.toString());
            } else {
                return null;
            }
            return payload;
        }
    }
    // #endregion

    // #region Override

    @Override
    public synchronized void initialize() {
        this.disposed = false;

        try {
            scheduler.execute(initializeHandler());
        } catch (Exception e) {
            this.logger.warn("Unable to initialize HueSyncHandler for {}: {}", this.thing.getUID(), e.getMessage(), e);
        }
    }

    @Override
    protected synchronized Configuration editConfiguration() {
        this.logger.debug("Configuration change detected.");

        return new Configuration(this.thing.getConfiguration().getProperties());
    }

    @Override
    public synchronized void handleCommand(ChannelUID channelUID, Command command) {
        var localConnection = this.connection;
        if (thing.getStatus() != ThingStatus.ONLINE || localConnection == null) {
            this.logger.warn("Device status: {} - Command {} for channel {} will be ignored",
                    thing.getStatus().toString(), command.toFullString(), channelUID.toString());
            return;
        }

        Channel channel = thing.getChannel(channelUID);

        if (channel == null) {
            logger.error("Channel UID:{} does not exist - please report this as an issue", channelUID);
            return;
        }

        if (command == RefreshType.REFRESH) {
            return;
        }
        String channelId = channel.getUID().getId();
        String deviceName = null;
        ObjectNode payload = null;
        if (HueSyncConstants.CHANNELS.DEVICE.INFORMATION.NAME.equals(channelId) && command instanceof StringType) {
            deviceName = command.toString();
        } else {
            payload = CommandConverter.executionPayload(channelId, command);
            if (payload == null) {
                logger.debug("Unsupported command {} for channel {}", command, channelUID);
                return;
            }
        }
        if (pendingCommands.size() >= MAX_PENDING_COMMANDS) {
            logger.warn("Command queue is full for {}; ignoring command for {}", thing.getUID(), channelUID);
            return;
        }
        pendingCommands.addLast(new PendingCommand(localConnection, updateGeneration, deviceName, payload));
        scheduleCommandWorker();
    }

    @Override
    public synchronized void dispose() {
        this.disposed = true;
        super.dispose();

        try {
            this.stopTasks();
            java.util.Optional.ofNullable(this.connection).ifPresent(HueSyncDeviceConnection::dispose);
            // initialize() may be called again on this instance, e.g. after a configuration change
            this.connection = null;
            this.deviceInfo = null;
        } catch (Exception e) {
            this.logger.warn("Failed to dispose thing {} ({})", this.thing.getLabel(), this.thing.getUID(), e);
        } finally {
            this.logger.debug("Thing {} ({}) disposed.", this.thing.getLabel(), this.thing.getUID());
        }
    }

    @Override
    public synchronized void handleRemoval() {
        // Unregister before reporting REMOVED, which leads to dispose() releasing the connection
        var localConnection = this.connection;
        if (localConnection != null) {
            localConnection.unregisterDevice();
        }

        super.handleRemoval();
    }

    // #endregion
}
