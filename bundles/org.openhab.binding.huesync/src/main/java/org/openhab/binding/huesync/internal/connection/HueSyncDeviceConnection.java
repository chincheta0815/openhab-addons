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
package org.openhab.binding.huesync.internal.connection;

import java.io.IOException;
import java.net.URISyntaxException;
import java.security.cert.CertificateException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.http.HttpMethod;
import org.openhab.binding.huesync.internal.HueSyncConstants;
import org.openhab.binding.huesync.internal.HueSyncConstants.ENDPOINTS;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDevice;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDeviceDetailed;
import org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution;
import org.openhab.binding.huesync.internal.api.dto.hdmi.HueSyncHdmi;
import org.openhab.binding.huesync.internal.api.dto.registration.HueSyncRegistration;
import org.openhab.binding.huesync.internal.api.dto.registration.HueSyncRegistrationRequest;
import org.openhab.binding.huesync.internal.config.HueSyncConfiguration;
import org.openhab.binding.huesync.internal.exceptions.HueSyncConnectionException;
import org.openhab.binding.huesync.internal.types.HueSyncExceptionHandler;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Channel;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.node.ObjectNode;

/**
 * Handles the connection to a Hue HDMI Sync Box using the official API.
 * 
 * @author Patrik Gfeller - Initial Contribution
 * @author Patrik Gfeller - Issue #18376, Exception message is not resolved using language resource strings
 */
@NonNullByDefault
public class HueSyncDeviceConnection {
    private final Logger logger = LoggerFactory.getLogger(HueSyncDeviceConnection.class);

    private final HueSyncConnection connection;
    private final HueSyncExceptionHandler exceptionHandler;

    private final Map<String, Consumer<Command>> deviceCommandExecutors = new HashMap<>();

    public HueSyncDeviceConnection(HttpClient httpClient, HueSyncConfiguration configuration,
            HueSyncExceptionHandler exceptionHandler) throws CertificateException, IOException, URISyntaxException {
        this.exceptionHandler = exceptionHandler;
        try {
            this.connection = new HueSyncConnection(httpClient, configuration);

            registerCommandHandlers();
        } catch (IOException | URISyntaxException | CertificateException e) {
            exceptionHandler.handle(e);
            throw e;
        }
    }

    // #region private

    private void registerCommandHandlers() {
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.DEVICE.INFORMATION.NAME,
                defaultHandler(HueSyncConstants.JSON.DEVICE.NAME));

        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.HDMIACTIVE,
                defaultHandler(HueSyncConstants.JSON.EXECUTION.HDMIACTIVE));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.HDMISOURCE,
                defaultHandler(HueSyncConstants.JSON.EXECUTION.HDMISOURCE));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.MODE,
                defaultHandler(HueSyncConstants.JSON.EXECUTION.MODE));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.SYNCACTIVE,
                defaultHandler(HueSyncConstants.JSON.EXECUTION.SYNCACTIVE));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS,
                defaultHandler(HueSyncConstants.JSON.EXECUTION.BRIGHTNESS));

        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.GAME.INTENSITY, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.GAME.ROOT, HueSyncConstants.JSON.EXECUTION.GAME.INTENSITY));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.GAME.BACKGROUNDLIGHTING, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.GAME.ROOT, HueSyncConstants.JSON.EXECUTION.GAME.BACKGROUNDLIGHTING));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.INTENSITY, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.MUSIC.ROOT, HueSyncConstants.JSON.EXECUTION.MUSIC.INTENSITY));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.PALETTE, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.MUSIC.ROOT, HueSyncConstants.JSON.EXECUTION.MUSIC.PALETTE));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.INTENSITY, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.VIDEO.ROOT, HueSyncConstants.JSON.EXECUTION.VIDEO.INTENSITY));
        this.deviceCommandExecutors.put(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.BACKGROUNDLIGHTING, defaultHandler(
                HueSyncConstants.JSON.EXECUTION.VIDEO.ROOT, HueSyncConstants.JSON.EXECUTION.VIDEO.BACKGROUNDLIGHTING));
    }

    private Consumer<Command> defaultHandler(String... payloadPath) {
        return command -> {
            execute(command, payloadPath);
        };
    }

    private void execute(Command command, String... payloadPath) {
        this.logger.debug("Command executor: {} - {}", String.join(".", payloadPath), command);

        if (!this.connection.isRegistered()) {
            this.logger.warn("Device is not registered - ignoring command: {}", command);
            return;
        }

        if (payloadPath.length == 0) {
            this.logger.error("No JSON payload path configured for command: {}", command);
            return;
        }

        ObjectNode payload = HueSyncConnection.OBJECT_MAPPER.createObjectNode();

        ObjectNode target = payload;
        for (int i = 0; i < payloadPath.length - 1; i++) {
            target = target.putObject(payloadPath[i]);
        }

        String property = payloadPath[payloadPath.length - 1];

        if (command instanceof QuantityType quantityCommand) {
            target.put(property, quantityCommand.intValue());
        } else if (command instanceof OnOffType) {
            target.put(property, command == OnOffType.ON);
        } else if (command instanceof StringType) {
            target.put(property, command.toString());
        } else {
            this.logger.warn("Type [{}] not supported by this connection", command.getClass().getCanonicalName());
            return;
        }

        try {
            String json = HueSyncConnection.OBJECT_MAPPER.writeValueAsString(payload);
            this.connection.executeRequest(HttpMethod.PUT, ENDPOINTS.EXECUTION, json, null);
        } catch (JacksonException | HueSyncConnectionException exception) {
            exceptionHandler.handle(exception);
        }
    }

    // #endregion

    public void executeCommand(Channel channel, Command command) {
        String uid = channel.getUID().getAsString();
        String commandId = channel.getUID().getId();

        this.logger.debug("Channel UID: {} - Command: {}", uid, command.toFullString());

        if (RefreshType.REFRESH.equals(command)) {
            return;
        }

        if (this.deviceCommandExecutors.containsKey(commandId)) {
            Objects.requireNonNull(this.deviceCommandExecutors.get(commandId)).accept(command);
        } else {
            this.logger.error("No executor registered for command {} - please report this as an issue", commandId);
        }
    }

    public @Nullable HueSyncDevice getDeviceInfo() throws Exception {
        return this.connection.executeGetRequest(ENDPOINTS.DEVICE, HueSyncDevice.class);
    }

    public @Nullable HueSyncDeviceDetailed getDetailedDeviceInfo() throws Exception {
        return this.connection.isRegistered()
                ? this.connection.executeRequest(HttpMethod.GET, ENDPOINTS.DEVICE, "", HueSyncDeviceDetailed.class)
                : null;
    }

    public @Nullable HueSyncHdmi getHdmiInfo() throws Exception {
        return this.connection.isRegistered()
                ? this.connection.executeRequest(HttpMethod.GET, ENDPOINTS.HDMI, "", HueSyncHdmi.class)
                : null;
    }

    public @Nullable HueSyncExecution getExecutionInfo() throws Exception {
        return this.connection.isRegistered()
                ? this.connection.executeRequest(HttpMethod.GET, ENDPOINTS.EXECUTION, "", HueSyncExecution.class)
                : null;
    }

    public @Nullable HueSyncRegistration registerDevice(String id) throws Exception {
        if (!id.isBlank()) {
            try {
                HueSyncRegistrationRequest dto = new HueSyncRegistrationRequest();
                dto.appName = HueSyncConstants.APPLICATION_NAME;
                dto.instanceName = id;

                String payload = HueSyncConnection.OBJECT_MAPPER.writeValueAsString(dto);

                HueSyncRegistration registration = this.connection.executeRequest(HttpMethod.POST,
                        ENDPOINTS.REGISTRATIONS, payload, HueSyncRegistration.class);
                if (registration != null) {
                    this.connection.updateAuthentication(id, registration.accessToken);

                    return registration;
                }
            } catch (JacksonException e) {
                this.logger.warn("Unable to parse registration response: {}", e.getMessage(), e);
            }
        }
        return null;
    }

    public boolean isRegistered() {
        return this.connection.isRegistered();
    }

    public void unregisterDevice() {
        try {
            this.connection.unregisterDevice();
        } catch (HueSyncConnectionException e) {
            this.logger.warn("Error while unregistering device: {}", e.getMessage(), e);
        }
    }

    public void dispose() {
        this.connection.dispose();
    }

    public void updateAuthentication(HueSyncConfiguration config) {
        this.logger.debug("Configure authentication for device {}:{} - Registration Id [{}]", config.host, config.port,
                config.registrationId);

        this.connection.updateAuthentication(config.registrationId, config.apiAccessToken);
    }
}
