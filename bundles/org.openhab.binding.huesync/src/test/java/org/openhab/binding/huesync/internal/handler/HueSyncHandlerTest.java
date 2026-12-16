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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.jmdns.ServiceInfo;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.security.auth.x500.X500Principal;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.HttpResponseException;
import org.eclipse.jetty.client.Request;
import org.eclipse.jetty.client.Response;
import org.eclipse.jetty.client.Result;
import org.eclipse.jetty.http.HttpMethod;
import org.eclipse.jetty.io.ClientConnector;
import org.eclipse.jetty.io.Transport;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openhab.binding.huesync.internal.HueSyncConstants;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDevice;
import org.openhab.binding.huesync.internal.api.dto.device.HueSyncDeviceDetailed;
import org.openhab.binding.huesync.internal.api.dto.execution.HueSyncExecution;
import org.openhab.binding.huesync.internal.api.dto.hdmi.HueSyncHdmi;
import org.openhab.binding.huesync.internal.api.dto.registration.HueSyncRegistration;
import org.openhab.binding.huesync.internal.config.HueSyncConfiguration;
import org.openhab.binding.huesync.internal.connection.HueSyncConnection;
import org.openhab.binding.huesync.internal.connection.HueSyncDeviceConnection;
import org.openhab.binding.huesync.internal.connection.HueSyncTrustManagerProvider;
import org.openhab.binding.huesync.internal.discovery.HueSyncDiscoveryParticipant;
import org.openhab.binding.huesync.internal.exceptions.HueSyncConnectionException;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncConnectionTask;
import org.openhab.binding.huesync.internal.handler.tasks.HueSyncUpdateTaskResult;
import org.openhab.binding.huesync.internal.types.HueSyncExceptionHandler;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.config.discovery.DiscoveryResult;
import org.openhab.core.io.net.http.HttpClientFactory;
import org.openhab.core.io.net.http.TlsTrustManagerProvider;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.PercentType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingRegistry;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.openhab.core.types.UnDefType;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceRegistration;
import org.slf4j.Logger;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

import tools.jackson.databind.node.ObjectNode;

/**
 * Regression tests for {@link HueSyncHandler}.
 *
 * <p>
 * Verifies the safe Optional handling introduced by Issue #19079:
 * <ul>
 * <li>dispose() does not throw NoSuchElementException when connection is empty</li>
 * <li>Handler lifecycle is safe against concurrent state changes</li>
 * </ul>
 *
 * @author Patrik Gfeller - Initial contribution
 * @author Patrik Gfeller - Issue #19079, Regression tests
 * @author Holger Friedrich - Tests for reconnect loop and connection leaks
 * @author Rouven Weiler - Tests for asynchronous commands and TLS identity
 */
@NonNullByDefault
@ExtendWith(MockitoExtension.class)
public class HueSyncHandlerTest {

    @SuppressWarnings("null")
    @Mock
    private @Nullable Thing thing;

    @SuppressWarnings("null")
    @Mock
    private @Nullable HttpClientFactory httpClientFactory;

    @SuppressWarnings("null")
    @Mock
    private @Nullable ThingHandlerCallback callback;
    private @Nullable HueSyncHandler handler;

    @SuppressWarnings("null")
    @Mock
    private @Nullable ScheduledExecutorService mockScheduler;

    @BeforeEach
    void setup() {
        when(httpClientFactory.getCommonHttpClient())
                .thenReturn(org.mockito.Mockito.mock(org.eclipse.jetty.client.HttpClient.class));
        handler = new HueSyncHandler(Objects.requireNonNull(thing), Objects.requireNonNull(httpClientFactory));
        Objects.requireNonNull(handler).setCallback(callback);
    }

    @Test
    @DisplayName("dispose() should not throw NoSuchElementException when connection is empty")
    void disposeWithEmptyConnection() {
        assertDoesNotThrow(Objects.requireNonNull(handler)::dispose);
    }

    @Test
    @DisplayName("Multiple successive dispose() calls should be safe")
    void multipleSuccessiveDisposeCalls() {
        HueSyncHandler h = Objects.requireNonNull(handler);
        assertDoesNotThrow(() -> {
            h.dispose();
            h.dispose();
        });
    }

    @Test
    @DisplayName("Initialize and dispose sequence should work correctly")
    void initializeAndDisposeSequence() {
        HueSyncHandler h = Objects.requireNonNull(handler);
        assertDoesNotThrow(() -> {
            h.initialize();
            h.dispose();
        });
    }

    @Test
    @DisplayName("handleUpdate with null DTO fields should set thing OFFLINE and trigger recovery")
    void handleUpdateWithNullDtoFieldsSetsThingOffline() throws Exception {
        // Arrange: inject a mock scheduler so exceptionHandler.handle() can call scheduler.execute()
        ScheduledExecutorService mockScheduler = this.mockScheduler;
        Field schedulerField = BaseThingHandler.class.getDeclaredField("scheduler");
        schedulerField.setAccessible(true);
        schedulerField.set(handler, mockScheduler);

        when(Objects.requireNonNull(thing).getUID()).thenReturn(new ThingUID("huesync", "box", "test"));

        // Act: invoke private handleUpdate with an all-null result (simulates connection returning
        // null for device info — possible when device becomes unregistered mid-poll)
        Method handleUpdate = HueSyncHandler.class.getDeclaredMethod("handleUpdate", HueSyncUpdateTaskResult.class);
        handleUpdate.setAccessible(true);
        handleUpdate.invoke(Objects.requireNonNull(handler), new HueSyncUpdateTaskResult());

        // Assert: thing must have been set OFFLINE so the recovery path can trigger re-init
        ArgumentCaptor<ThingStatusInfo> captor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(captor.capture());
        assertThat(captor.getValue().getStatus(), is(ThingStatus.OFFLINE));
    }

    @Test
    @DisplayName("An error while the connect task is active must not restart it without delay")
    void errorWhileConnectTaskIsActiveDoesNotRestart() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.tasks.put(HueSyncHandler.TASKS.CONNECT, mock(ScheduledFuture.class));

        getExceptionHandler(h).handle(new HueSyncConnectionException("@text/connection.generic-error"));

        ArgumentCaptor<ThingStatusInfo> captor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(captor.capture());
        assertThat(captor.getValue().getStatus(), is(ThingStatus.OFFLINE));
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    void certificateLoadFailureIsConfigurationErrorWithoutImmediateRetry() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.tasks.put(HueSyncHandler.TASKS.CONNECT, mock(ScheduledFuture.class));

        getExceptionHandler(h).handle(new CertificateException("CA unavailable"));

        ArgumentCaptor<ThingStatusInfo> status = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(status.capture());
        assertThat(status.getValue().getStatus(), is(ThingStatus.OFFLINE));
        assertThat(status.getValue().getStatusDetail(), is(ThingStatusDetail.CONFIGURATION_ERROR));
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    @DisplayName("An error reported after dispose() must neither update the status nor restart tasks")
    void errorAfterDisposeIsIgnored() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.dispose();

        getExceptionHandler(h).handle(new HueSyncConnectionException("@text/connection.generic-error"));

        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    @DisplayName("A connection that cannot provide device information is disposed")
    void failedConnectionIsDisposed() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.tasks.put(HueSyncHandler.TASKS.CONNECT, mock(ScheduledFuture.class));
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        when(connection.getDeviceInfo()).thenThrow(new HueSyncConnectionException("@text/connection.generic-error"));

        invokeHandleConnection(h, connection);

        verify(connection).dispose();
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    @DisplayName("A connection established after dispose() is disposed and not used")
    void connectionAfterDisposeIsDisposed() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.dispose();
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);

        invokeHandleConnection(h, connection);

        verify(connection).dispose();
        verify(connection, never()).getDeviceInfo();
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    void connectionFromPreviousGenerationIsDisposedAfterReinitialization() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        h.dispose();
        h.initialize();
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);

        invokeHandleConnection(h, connection);

        verify(connection).dispose();
        verify(connection, never()).getDeviceInfo();
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void connectionFromCurrentGenerationStartsNextTask() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        HueSyncDevice device = new HueSyncDevice();
        device.apiLevel = HueSyncConstants.MINIMAL_API_VERSION;
        when(connection.getDeviceInfo()).thenReturn(device);

        invokeHandleConnection(h, connection);

        verify(connection, never()).dispose();
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void disposeDoesNotWaitForDeviceInfoOrAcceptStaleConnection() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        HueSyncDevice device = new HueSyncDevice();
        device.apiLevel = HueSyncConstants.MINIMAL_API_VERSION;
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(connection.getDeviceInfo()).thenAnswer(invocation -> {
            started.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Device information request was not released");
            }
            return device;
        });

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> fetching = executor.submit(() -> {
                try {
                    invokeHandleConnection(h, connection);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            });
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                executor.submit(h::dispose).get(5, TimeUnit.SECONDS);
            } finally {
                release.countDown();
            }
            fetching.get(5, TimeUnit.SECONDS);
        }

        verify(connection).dispose();
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    void deviceInfoFailureFromPreviousGenerationDoesNotChangeNewStatus() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        when(connection.getDeviceInfo()).thenAnswer(invocation -> {
            h.dispose();
            h.initialize();
            throw new HueSyncConnectionException("stale TLS failure");
        });

        invokeHandleConnection(h, connection);

        verify(connection).dispose();
        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void registrationFromPreviousGenerationIsIgnoredAfterReinitialization() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        h.dispose();
        h.initialize();
        HueSyncRegistration registration = new HueSyncRegistration();
        registration.registrationId = "old-registration";
        registration.accessToken = "old-token";
        Method handleRegistration = HueSyncHandler.class.getDeclaredMethod("handleRegistration", long.class,
                HueSyncDeviceConnection.class, HueSyncRegistration.class);
        handleRegistration.setAccessible(true);

        handleRegistration.invoke(h, 0L, connection, registration);

        verify(Objects.requireNonNull(callback), never()).thingUpdated(any());
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void registrationFromCurrentGenerationUpdatesCredentials() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        Configuration configuration = new Configuration();
        when(Objects.requireNonNull(thing).getConfiguration()).thenReturn(configuration);
        when(Objects.requireNonNull(thing).getProperties()).thenReturn(Map.of());
        HueSyncRegistration registration = new HueSyncRegistration();
        registration.registrationId = "registration";
        registration.accessToken = "token";
        Method handleRegistration = HueSyncHandler.class.getDeclaredMethod("handleRegistration", long.class,
                HueSyncDeviceConnection.class, HueSyncRegistration.class);
        handleRegistration.setAccessible(true);

        handleRegistration.invoke(h, 0L, connection, registration);

        assertThat(configuration.get(HueSyncConstants.REGISTRATION_ID), is("registration"));
        assertThat(configuration.get(HueSyncConstants.API_TOKEN), is("token"));
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void taskErrorFromPreviousGenerationIsIgnoredAfterReinitialization() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        h.dispose();
        h.initialize();
        Method handleError = HueSyncHandler.class.getDeclaredMethod("handleTaskException", long.class,
                HueSyncDeviceConnection.class, Exception.class);
        handleError.setAccessible(true);

        handleError.invoke(h, 0L, connection, new HueSyncConnectionException("stale"));

        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void taskErrorFromCurrentGenerationStartsRecovery() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        Method handleError = HueSyncHandler.class.getDeclaredMethod("handleTaskException", long.class,
                HueSyncDeviceConnection.class, Exception.class);
        handleError.setAccessible(true);

        handleError.invoke(h, 0L, connection, new HueSyncConnectionException("unavailable"));

        ArgumentCaptor<ThingStatusInfo> status = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(status.capture());
        assertThat(status.getValue().getStatus(), is(ThingStatus.OFFLINE));
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void trustManagerUsesBundledSyncBoxCaWithoutConnectingToDevice() throws Exception {
        HueSyncTrustManagerProvider provider = new HueSyncTrustManagerProvider("unreachable.invalid", 443);
        try (var input = Objects
                .requireNonNull(HueSyncTrustManagerProvider.class.getResourceAsStream("/hsb_cacert.pem"))) {
            X509Certificate expected = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(input);
            assertThat(provider.getHostName(), is("unreachable.invalid:443"));
            assertThat(List.of(provider.getTrustManager().getAcceptedIssuers()), is(List.of(expected)));
            provider.getTrustManager().checkServerTrusted(new X509Certificate[] { expected }, "EC");
        }
    }

    @Test
    void trustManagerRejectsMissingEmptyAndMalformedCaResources() throws Exception {
        Method create = HueSyncTrustManagerProvider.class.getDeclaredMethod("createTrustManager", InputStream.class);
        create.setAccessible(true);
        InvocationTargetException missing = assertThrows(InvocationTargetException.class,
                () -> create.invoke(HueSyncTrustManagerProvider.class, new Object[] { null }));
        assertInstanceOf(CertificateException.class, missing.getCause());
        InvocationTargetException empty = assertThrows(InvocationTargetException.class,
                () -> create.invoke(HueSyncTrustManagerProvider.class, new ByteArrayInputStream(new byte[0])));
        assertInstanceOf(CertificateException.class, empty.getCause());
        InvocationTargetException malformed = assertThrows(InvocationTargetException.class,
                () -> create.invoke(HueSyncTrustManagerProvider.class,
                        new ByteArrayInputStream("invalid".getBytes(StandardCharsets.UTF_8))));
        assertInstanceOf(CertificateException.class, malformed.getCause());
    }

    @Test
    void deviceIdentityRequiresOneMatchingCommonNameAfterTrustValidation() throws Exception {
        X509ExtendedTrustManager delegate = mock(X509ExtendedTrustManager.class);
        X509ExtendedTrustManager manager = identityTrustManager(delegate, "c42996000000");
        X509Certificate certificate = mock(X509Certificate.class);
        X509Certificate[] chain = { certificate };
        when(certificate.getSubjectX500Principal()).thenReturn(new X500Principal("CN=C42996000000"),
                new X500Principal("CN=c42996000000"), new X500Principal("CN=c42996000000"),
                new X500Principal("CN=c42996000001"), new X500Principal("O=No Common Name"),
                new X500Principal("CN=C42996000000+CN=C42996000001"));

        assertDoesNotThrow(() -> manager.checkServerTrusted(chain, "EC"));
        SSLEngine engine = mock(SSLEngine.class);
        assertDoesNotThrow(() -> manager.checkServerTrusted(chain, "EC", engine));
        Socket socket = mock(Socket.class);
        assertDoesNotThrow(() -> manager.checkServerTrusted(chain, "EC", socket));
        assertThrows(CertificateException.class, () -> manager.checkServerTrusted(chain, "EC"));
        assertThrows(CertificateException.class, () -> manager.checkServerTrusted(chain, "EC"));
        assertThrows(CertificateException.class, () -> manager.checkServerTrusted(chain, "EC"));
        verify(delegate, times(4)).checkServerTrusted(chain, "EC");
        verify(delegate).checkServerTrusted(chain, "EC", engine);
        verify(delegate).checkServerTrusted(chain, "EC", socket);
    }

    private X509ExtendedTrustManager identityTrustManager(X509ExtendedTrustManager delegate, String deviceId)
            throws Exception {
        Class<?> type = Class.forName(HueSyncTrustManagerProvider.class.getName() + "$DeviceIdentityTrustManager");
        Constructor<?> constructor = type.getDeclaredConstructor(X509ExtendedTrustManager.class, String.class);
        constructor.setAccessible(true);
        return assertInstanceOf(X509ExtendedTrustManager.class, constructor.newInstance(delegate, deviceId));
    }

    @Test
    void trustManagerRejectsMismatchedHostName() throws Exception {
        HueSyncTrustManagerProvider provider = new HueSyncTrustManagerProvider("wrong.invalid", 443);
        X509Certificate trusted = provider.getTrustManager().getAcceptedIssuers()[0];
        SSLEngine engine = mock(SSLEngine.class);
        SSLSession session = mock(SSLSession.class);
        SSLParameters parameters = new SSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        when(engine.getHandshakeSession()).thenReturn(session);
        when(engine.getSSLParameters()).thenReturn(parameters);
        when(session.getPeerHost()).thenReturn("root-hsb", "wrong.invalid");

        assertDoesNotThrow(
                () -> provider.getTrustManager().checkServerTrusted(new X509Certificate[] { trusted }, "EC", engine));
        assertThrows(CertificateException.class,
                () -> provider.getTrustManager().checkServerTrusted(new X509Certificate[] { trusted }, "EC", engine));
    }

    @Test
    void identityTransportKeepsResolvedIpAndUsesDeviceIdAsPeerName() throws Exception {
        Transport transport = identityTransport("C42996000000");
        ClientConnector connector = mock(ClientConnector.class);
        Map<String, Object> context = new HashMap<>();
        context.put(ClientConnector.CONTEXT_KEY, connector);
        context.put(Transport.CONTEXT_KEY, transport);

        transport.connect(new InetSocketAddress("127.0.0.1", 8443), context);

        ArgumentCaptor<SocketAddress> address = forClass(SocketAddress.class);
        verify(connector).connect(address.capture(), same(context));
        InetSocketAddress target = assertInstanceOf(InetSocketAddress.class, address.getValue());
        assertThat(target.getHostString(), is("C42996000000"));
        assertThat(target.getAddress().getHostAddress(), is("127.0.0.1"));
        assertThat(target.getPort(), is(8443));
        assertTrue(transport.requiresDomainNameResolution());
        assertEquals(transport, identityTransport("C42996000000"));
        assertEquals(transport.hashCode(), identityTransport("C42996000000").hashCode());
        assertNotEquals(transport, identityTransport("C42996000001"));

        Inet6Address scoped = Inet6Address.getByAddress(null, InetAddress.getByName("fe80::1").getAddress(), 7);
        transport.connect(new InetSocketAddress(scoped, 8443), context);
        address = forClass(SocketAddress.class);
        verify(connector, times(2)).connect(address.capture(), same(context));
        InetSocketAddress ipv6Target = assertInstanceOf(InetSocketAddress.class, address.getAllValues().get(1));
        assertThat(ipv6Target.getHostString(), is("C42996000000"));
        assertThat(assertInstanceOf(Inet6Address.class, ipv6Target.getAddress()).getScopeId(), is(7));
        assertThrows(IllegalArgumentException.class,
                () -> transport.connect(InetSocketAddress.createUnresolved("invalid", 8443), context));
    }

    @Test
    @Timeout(180)
    void tlsChecksDeviceIdentityAndCaWhenConnectingByIp(@TempDir Path directory) throws Exception {
        String identity = "c42996000000";
        Path store = directory.resolve("server.p12");
        Path caStore = directory.resolve("ca.p12");
        Path caCertificate = directory.resolve("ca.pem");
        Path request = directory.resolve("server.csr");
        Path signedCertificate = directory.resolve("server.pem");
        Path mismatchStore = directory.resolve("mismatch.p12");
        Path mismatchRequest = directory.resolve("mismatch.csr");
        Path mismatchCertificate = directory.resolve("mismatch.pem");
        runKeytool(directory, "-genkeypair", "-alias", "ca", "-keyalg", "EC", "-storetype", "PKCS12", "-keystore",
                caStore.toString(), "-storepass", "fixture-password", "-dname", "CN=Test CA", "-ext", "bc=ca:true",
                "-ext", "ku=keyCertSign,cRLSign", "-validity", "2", "-noprompt");
        runKeytool(directory, "-genkeypair", "-alias", "test", "-keyalg", "EC", "-storetype", "PKCS12", "-keystore",
                store.toString(), "-storepass", "fixture-password", "-dname", "CN=" + identity.toUpperCase(Locale.ROOT),
                "-validity", "2", "-noprompt");
        runKeytool(directory, "-certreq", "-alias", "test", "-keystore", store.toString(), "-storepass",
                "fixture-password", "-file", request.toString());
        runKeytool(directory, "-gencert", "-alias", "ca", "-keystore", caStore.toString(), "-storepass",
                "fixture-password", "-infile", request.toString(), "-outfile", signedCertificate.toString(), "-rfc",
                "-ext", "ku=digitalSignature", "-ext", "eku=serverAuth", "-validity", "2");
        runKeytool(directory, "-exportcert", "-alias", "ca", "-keystore", caStore.toString(), "-storepass",
                "fixture-password", "-file", caCertificate.toString(), "-rfc");
        runKeytool(directory, "-importcert", "-alias", "ca", "-keystore", store.toString(), "-storepass",
                "fixture-password", "-file", caCertificate.toString(), "-noprompt");
        runKeytool(directory, "-importcert", "-alias", "test", "-keystore", store.toString(), "-storepass",
                "fixture-password", "-file", signedCertificate.toString(), "-noprompt");
        runKeytool(directory, "-genkeypair", "-alias", "test", "-keyalg", "EC", "-storetype", "PKCS12", "-keystore",
                mismatchStore.toString(), "-storepass", "fixture-password", "-dname", "CN=C42996000001", "-validity",
                "2", "-noprompt");
        runKeytool(directory, "-certreq", "-alias", "test", "-keystore", mismatchStore.toString(), "-storepass",
                "fixture-password", "-file", mismatchRequest.toString());
        runKeytool(directory, "-gencert", "-alias", "ca", "-keystore", caStore.toString(), "-storepass",
                "fixture-password", "-infile", mismatchRequest.toString(), "-outfile", mismatchCertificate.toString(),
                "-rfc", "-ext", "ku=digitalSignature", "-ext", "eku=serverAuth", "-ext", "san=dns:" + identity,
                "-validity", "2");

        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(store)) {
            keys.load(input, "fixture-password".toCharArray());
        }
        assertEquals(2, Objects.requireNonNull(keys.getCertificateChain("test")).length);
        X509Certificate unrelated = (X509Certificate) keys.getCertificate("test");
        HueSyncTrustManagerProvider provider = new HueSyncTrustManagerProvider("127.0.0.1", 443);
        assertThrows(CertificateException.class,
                () -> provider.getTrustManager().checkServerTrusted(new X509Certificate[] { unrelated }, "EC"));
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(keys, "fixture-password".toCharArray());
        SSLContext serverContext = SSLContext.getInstance("TLS");
        serverContext.init(managers.getKeyManagers(), null, null);
        Method createTrustManager = HueSyncTrustManagerProvider.class.getDeclaredMethod("createTrustManager",
                InputStream.class);
        createTrustManager.setAccessible(true);
        X509ExtendedTrustManager testTrustManager;
        try (InputStream input = Files.newInputStream(caCertificate)) {
            testTrustManager = assertInstanceOf(X509ExtendedTrustManager.class,
                    createTrustManager.invoke(HueSyncTrustManagerProvider.class, input));
        }
        CertificateFactory certificates = CertificateFactory.getInstance("X.509");
        X509Certificate mismatched;
        X509Certificate testCa;
        try (InputStream input = Files.newInputStream(mismatchCertificate)) {
            mismatched = (X509Certificate) certificates.generateCertificate(input);
        }
        try (InputStream input = Files.newInputStream(caCertificate)) {
            testCa = (X509Certificate) certificates.generateCertificate(input);
        }
        X509Certificate[] mismatchedChain = { mismatched, testCa };
        SSLEngine engine = mock(SSLEngine.class);
        SSLSession session = mock(SSLSession.class);
        SSLParameters parameters = new SSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        when(engine.getHandshakeSession()).thenReturn(session);
        when(engine.getSSLParameters()).thenReturn(parameters);
        when(session.getPeerHost()).thenReturn(identity);
        X509ExtendedTrustManager caTrustManager = testTrustManager;
        assertDoesNotThrow(() -> caTrustManager.checkServerTrusted(mismatchedChain, "ECDHE_ECDSA", engine));
        testTrustManager = identityTrustManager(testTrustManager, identity);
        X509ExtendedTrustManager identityManager = testTrustManager;
        assertThrows(CertificateException.class,
                () -> identityManager.checkServerTrusted(mismatchedChain, "ECDHE_ECDSA", engine));
        SSLContext trustedContext = SSLContext.getInstance("TLS");
        trustedContext.init(null, new TrustManager[] { testTrustManager }, null);
        HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(serverContext));
        AtomicInteger requests = new AtomicInteger();
        server.createContext("/", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                byte[] response = "{\"name\":\"Test\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        SslContextFactory.Client trustedTls = new SslContextFactory.Client();
        trustedTls.setSslContext(trustedContext);
        trustedTls.setEndpointIdentificationAlgorithm("HTTPS");
        SslContextFactory.Client untrustedTls = new SslContextFactory.Client();
        untrustedTls.setEndpointIdentificationAlgorithm("HTTPS");
        HttpClient trusted = new HttpClient();
        trusted.setSslContextFactory(trustedTls);
        HttpClient untrusted = new HttpClient();
        untrusted.setSslContextFactory(untrustedTls);
        try {
            server.start();
            trusted.start();
            untrusted.start();
            String url = "https://127.0.0.1:" + server.getAddress().getPort() + "/";
            assertThat(trusted.newRequest(url).transport(identityTransport(identity)).timeout(5, TimeUnit.SECONDS)
                    .send().getStatus(), is(200));
            assertThrows(ExecutionException.class, () -> trusted.newRequest(url)
                    .transport(identityTransport("c42996000001")).timeout(5, TimeUnit.SECONDS).send());
            assertThrows(ExecutionException.class, () -> untrusted.newRequest(url)
                    .transport(identityTransport(identity)).timeout(5, TimeUnit.SECONDS).send());
            assertThrows(ExecutionException.class, () -> trusted.newRequest(url).timeout(5, TimeUnit.SECONDS).send());
            assertThat(requests.get(), is(1));

            HueSyncConnection connection = mock(HueSyncConnection.class, CALLS_REAL_METHODS);
            setConnectionField(connection, "httpClient", trusted);
            setConnectionField(connection, "host", "127.0.0.1");
            setConnectionField(connection, "port", server.getAddress().getPort());
            setConnectionField(connection, "deviceTransport", identityTransport(identity));
            Method get = HueSyncConnection.class.getDeclaredMethod("executeGetRequest", String.class, Class.class);
            get.setAccessible(true);
            HueSyncDevice device = assertInstanceOf(HueSyncDevice.class,
                    get.invoke(connection, "device", HueSyncDevice.class));
            assertThat(device.name, is("Test"));
            Method put = HueSyncConnection.class.getDeclaredMethod("executePutAsync", String.class, String.class);
            put.setAccessible(true);
            CompletableFuture<?> update = assertInstanceOf(CompletableFuture.class,
                    put.invoke(connection, "device", "{\"name\":\"Test\"}"));
            assertThat(update.get(5, TimeUnit.SECONDS), is(true));
        } finally {
            trusted.stop();
            untrusted.stop();
            server.stop(0);
        }
    }

    private void runKeytool(Path directory, String... arguments) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
        Collections.addAll(command, arguments);
        Path output = directory.resolve("keytool.log");
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "Keytool timed out");
            assertEquals(0, process.exitValue(), Files.readString(output));
        } finally {
            process.destroyForcibly();
        }
    }

    @Test
    void discoveryIncludesOnlyValidDeviceId() {
        HueSyncDiscoveryParticipant participant = new HueSyncDiscoveryParticipant(mock(ThingRegistry.class));
        ServiceInfo service = mock(ServiceInfo.class);
        when(service.getName()).thenReturn("HueSyncBox-C42996000000");
        when(service.getHostAddresses()).thenReturn(new String[] { "192.0.2.1" });
        when(service.getPort()).thenReturn(443);
        when(service.getPropertyString("uniqueid")).thenReturn("C42996000000", "not-an-id", null);

        DiscoveryResult valid = Objects.requireNonNull(participant.createResult(service));
        DiscoveryResult invalid = Objects.requireNonNull(participant.createResult(service));
        DiscoveryResult missing = Objects.requireNonNull(participant.createResult(service));

        assertThat(valid.getProperties().get(HueSyncConstants.PARAMETER_DEVICE_ID), is("C42996000000"));
        assertFalse(invalid.getProperties().containsKey(HueSyncConstants.PARAMETER_DEVICE_ID));
        assertFalse(missing.getProperties().containsKey(HueSyncConstants.PARAMETER_DEVICE_ID));
        assertThat(valid.getThingUID(), is(invalid.getThingUID()));
    }

    @Test
    void invalidDeviceIdIsConfigurationErrorWithoutStartingTasks() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        when(Objects.requireNonNull(thing).getConfiguration())
                .thenReturn(new Configuration(Map.of(HueSyncConstants.PARAMETER_DEVICE_ID, "invalid")));
        Method startTasks = HueSyncHandler.class.getDeclaredMethod("startTasks");
        startTasks.setAccessible(true);

        startTasks.invoke(h);

        ArgumentCaptor<ThingStatusInfo> status = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(callback)).statusUpdated(eq(Objects.requireNonNull(thing)), status.capture());
        assertThat(status.getValue().getStatus(), is(ThingStatus.OFFLINE));
        assertThat(status.getValue().getStatusDetail(), is(ThingStatusDetail.CONFIGURATION_ERROR));
        verify(Objects.requireNonNull(mockScheduler), never()).scheduleWithFixedDelay(any(), any(Long.class),
                any(Long.class), any());
    }

    @Test
    void invalidDeviceIdCannotCreateConnection() {
        HueSyncConfiguration configuration = new HueSyncConfiguration();
        configuration.host = "192.0.2.1";
        configuration.deviceId = "bad.invalid";

        assertThrows(CertificateException.class, () -> new HueSyncConnection(mock(HttpClient.class), configuration));
    }

    @Test
    void connectionTaskReportsInvalidDeviceIdOnlyOnce() {
        HueSyncHandler taskHandler = mock(HueSyncHandler.class);
        Thing taskThing = mock(Thing.class);
        HueSyncExceptionHandler errors = mock(HueSyncExceptionHandler.class);
        List<HueSyncDeviceConnection> connected = new ArrayList<>();
        when(taskHandler.getThing()).thenReturn(taskThing);
        when(taskThing.getConfiguration()).thenReturn(new Configuration(
                Map.of(HueSyncConstants.PARAMETER_HOST, "192.0.2.1", HueSyncConstants.PARAMETER_DEVICE_ID, "invalid")));

        new HueSyncConnectionTask(taskHandler, mock(HttpClient.class), connected::add, errors).run();

        assertTrue(connected.isEmpty());
        verify(errors, times(1)).handle(any(CertificateException.class));
    }

    @Test
    void changingDeviceIdDisposesOldConnectionAndReinitializes() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        Configuration configuration = new Configuration(Map.of(HueSyncConstants.PARAMETER_HOST, "192.0.2.1"));
        when(Objects.requireNonNull(thing).getConfiguration()).thenReturn(configuration);
        when(Objects.requireNonNull(thing).getStatus()).thenReturn(ThingStatus.ONLINE);

        h.handleConfigurationUpdate(Map.of(HueSyncConstants.PARAMETER_DEVICE_ID, "C42996000000"));

        verify(connection).dispose();
        assertThat(configuration.get(HueSyncConstants.PARAMETER_DEVICE_ID), is("C42996000000"));
        verify(Objects.requireNonNull(mockScheduler)).execute(any());
    }

    @Test
    void initializationFromPreviousGenerationDoesNotRestartTasks() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        injectScheduler(h);
        when(Objects.requireNonNull(thing).getConfiguration()).thenReturn(new Configuration());

        h.initialize();
        h.dispose();
        h.initialize();
        scheduledTask(0).run();
        verify(Objects.requireNonNull(mockScheduler), never()).scheduleWithFixedDelay(any(), any(Long.class),
                any(Long.class), any());
        scheduledTask(1).run();
        verify(Objects.requireNonNull(mockScheduler)).scheduleWithFixedDelay(any(), eq(0L), eq(10L),
                eq(TimeUnit.SECONDS));
    }

    @Test
    void connectionRegistersAndReleasesTrustProviderForDeviceId() throws Exception {
        Bundle bundle = mock(Bundle.class);
        BundleContext context = mock(BundleContext.class);
        ServiceRegistration<?> registration = mock(ServiceRegistration.class);
        when(bundle.getBundleContext()).thenReturn(context);
        doReturn(registration).when(context).registerService(eq(TlsTrustManagerProvider.class.getName()), any(),
                isNull());
        HueSyncConfiguration configuration = new HueSyncConfiguration();
        configuration.host = "192.0.2.1";
        configuration.deviceId = "C42996000000";
        try (MockedStatic<FrameworkUtil> framework = mockStatic(FrameworkUtil.class)) {
            framework.when(() -> FrameworkUtil.getBundle(HueSyncConnection.class)).thenReturn(bundle);
            HueSyncConnection connection = new HueSyncConnection(mock(HttpClient.class), configuration);

            ArgumentCaptor<Object> service = forClass(Object.class);
            verify(context).registerService(eq(TlsTrustManagerProvider.class.getName()), service.capture(), isNull());
            TlsTrustManagerProvider provider = assertInstanceOf(TlsTrustManagerProvider.class, service.getValue());
            assertThat(provider.getHostName(), is("c42996000000:443"));
            Field transport = HueSyncConnection.class.getDeclaredField("deviceTransport");
            transport.setAccessible(true);
            assertEquals(identityTransport("c42996000000"), transport.get(connection));
            Method dispose = HueSyncConnection.class.getDeclaredMethod("dispose");
            dispose.setAccessible(true);
            dispose.invoke(connection);
            verify(registration).unregister();
        }
    }

    @Test
    void connectionWithoutDeviceIdUsesConfiguredHostForTls() throws Exception {
        Bundle bundle = mock(Bundle.class);
        BundleContext context = mock(BundleContext.class);
        ServiceRegistration<?> registration = mock(ServiceRegistration.class);
        when(bundle.getBundleContext()).thenReturn(context);
        doReturn(registration).when(context).registerService(eq(TlsTrustManagerProvider.class.getName()), any(),
                isNull());
        HueSyncConfiguration configuration = new HueSyncConfiguration();
        configuration.host = "192.0.2.1";
        try (MockedStatic<FrameworkUtil> framework = mockStatic(FrameworkUtil.class)) {
            framework.when(() -> FrameworkUtil.getBundle(HueSyncConnection.class)).thenReturn(bundle);
            HueSyncConnection connection = new HueSyncConnection(mock(HttpClient.class), configuration);

            ArgumentCaptor<Object> service = forClass(Object.class);
            verify(context).registerService(eq(TlsTrustManagerProvider.class.getName()), service.capture(), isNull());
            TlsTrustManagerProvider provider = assertInstanceOf(TlsTrustManagerProvider.class, service.getValue());
            assertThat(provider.getHostName(), is("192.0.2.1:443"));
            Field transport = HueSyncConnection.class.getDeclaredField("deviceTransport");
            transport.setAccessible(true);
            assertNull(transport.get(connection));
            Method dispose = HueSyncConnection.class.getDeclaredMethod("dispose");
            dispose.setAccessible(true);
            dispose.invoke(connection);
            verify(registration).unregister();
        }
    }

    @Test
    void identityTransportIsAppliedToGetAndPut() throws Exception {
        HueSyncConnection connection = mock(HueSyncConnection.class, CALLS_REAL_METHODS);
        HttpClient client = mock(HttpClient.class);
        Request request = mock(Request.class);
        Transport transport = identityTransport("C42996000000");
        setConnectionField(connection, "httpClient", client);
        setConnectionField(connection, "host", "127.0.0.1");
        setConnectionField(connection, "port", 443);
        setConnectionField(connection, "deviceTransport", transport);
        when(client.newRequest("https://127.0.0.1:443/api/v1/device")).thenReturn(request);
        when(request.method(HttpMethod.GET)).thenReturn(request);
        when(request.method(HttpMethod.PUT)).thenReturn(request);
        when(request.timeout(1, TimeUnit.SECONDS)).thenReturn(request);
        ContentResponse response = mock(ContentResponse.class);
        when(request.send()).thenReturn(response);
        when(response.getStatus()).thenReturn(200);
        when(response.getContentAsString()).thenReturn("{\"name\":\"Test\"}");
        Method get = HueSyncConnection.class.getDeclaredMethod("executeGetRequest", String.class, Class.class);
        get.setAccessible(true);
        Method put = HueSyncConnection.class.getDeclaredMethod("executePutAsync", String.class, String.class);
        put.setAccessible(true);

        HueSyncDevice result = assertInstanceOf(HueSyncDevice.class,
                get.invoke(connection, "device", HueSyncDevice.class));
        CompletableFuture<?> pending = assertInstanceOf(CompletableFuture.class,
                put.invoke(connection, "device", "{\"name\":\"Test\"}"));

        assertThat(result.name, is("Test"));
        verify(request, times(2)).transport(transport);
        verify(request, times(2)).followRedirects(false);
        pending.cancel(true);
    }

    private Transport identityTransport(String deviceId) throws Exception {
        Class<?> type = Class.forName(HueSyncConnection.class.getName() + "$DeviceIdentityTransport");
        Constructor<?> constructor = type.getDeclaredConstructor(String.class);
        constructor.setAccessible(true);
        return assertInstanceOf(Transport.class, constructor.newInstance(deviceId));
    }

    @Test
    void deviceAndExecutionUpdatesUseTheirEndpoints() throws Exception {
        try (MockedConstruction<HueSyncConnection> connections = mockConstruction(HueSyncConnection.class)) {
            HueSyncDeviceConnection deviceConnection = new HueSyncDeviceConnection(mock(HttpClient.class),
                    new HueSyncConfiguration());
            HueSyncConnection connection = connections.constructed().getFirst();
            Method isRegistered = HueSyncConnection.class.getDeclaredMethod("isRegistered");
            isRegistered.setAccessible(true);
            when((boolean) Objects.requireNonNull(isRegistered.invoke(connection))).thenReturn(true);
            ObjectNode execution = HueSyncConnection.OBJECT_MAPPER.createObjectNode();
            execution.putObject("music").put("palette", "neutral");

            Method executePutAsync = HueSyncConnection.class.getDeclaredMethod("executePutAsync", String.class,
                    String.class);
            executePutAsync.setAccessible(true);
            when(executePutAsync.invoke(connection, "device", "{\"name\":\"Living Room\"}"))
                    .thenReturn(CompletableFuture.completedFuture(true));
            when(executePutAsync.invoke(connection, "execution", "{\"music\":{\"palette\":\"neutral\"}}"))
                    .thenReturn(CompletableFuture.completedFuture(true));
            assertTrue(deviceConnection.updateDeviceName("Living Room").join());
            assertTrue(deviceConnection.updateExecution(execution).join());
        }
    }

    @Test
    void asynchronousPutHandlesResponseFailureAndCancellation() throws Exception {
        HueSyncConnection connection = mock(HueSyncConnection.class, CALLS_REAL_METHODS);
        HttpClient client = mock(HttpClient.class);
        Request request = mock(Request.class);
        setConnectionField(connection, "httpClient", client);
        setConnectionField(connection, "host", "127.0.0.1");
        setConnectionField(connection, "port", 443);
        setConnectionField(connection, "logger", mock(Logger.class));
        when(client.newRequest("https://127.0.0.1:443/api/v1/device")).thenReturn(request);
        when(request.method(HttpMethod.PUT)).thenReturn(request);
        when(request.timeout(1, TimeUnit.SECONDS)).thenReturn(request);
        Method put = HueSyncConnection.class.getDeclaredMethod("executePutAsync", String.class, String.class);
        put.setAccessible(true);

        CompletableFuture<?> success = assertInstanceOf(CompletableFuture.class,
                put.invoke(connection, "device", "{\"name\":\"Living Room\"}"));
        assertFalse(success.isDone());
        ArgumentCaptor<Response.CompleteListener> listeners = forClass(Response.CompleteListener.class);
        verify(request).send(listeners.capture());
        Result successResult = mock(Result.class);
        Response successResponse = mock(Response.class);
        when(successResult.getResponse()).thenReturn(successResponse);
        when(successResponse.getStatus()).thenReturn(200);
        listeners.getValue().onComplete(successResult);
        assertThat(success.join(), is(true));

        CompletableFuture<?> failure = assertInstanceOf(CompletableFuture.class,
                put.invoke(connection, "device", "{\"name\":\"Living Room\"}"));
        listeners = forClass(Response.CompleteListener.class);
        verify(request, times(2)).send(listeners.capture());
        Result failedResult = mock(Result.class);
        Response failedResponse = mock(Response.class);
        when(failedResult.getResponse()).thenReturn(failedResponse);
        when(failedResponse.getStatus()).thenReturn(401);
        when(failedResponse.getReason()).thenReturn("Unauthorized");
        listeners.getAllValues().get(1).onComplete(failedResult);
        CompletionException exception = assertThrows(CompletionException.class, failure::join);
        HueSyncConnectionException cause = assertInstanceOf(HueSyncConnectionException.class, exception.getCause());
        assertInstanceOf(HttpResponseException.class, cause.getInnerException());

        CompletableFuture<?> timeout = assertInstanceOf(CompletableFuture.class,
                put.invoke(connection, "device", "{\"name\":\"Living Room\"}"));
        listeners = forClass(Response.CompleteListener.class);
        verify(request, times(3)).send(listeners.capture());
        Result timedOut = mock(Result.class);
        when(timedOut.getFailure()).thenReturn(new TimeoutException("timeout"));
        listeners.getAllValues().get(2).onComplete(timedOut);
        CompletionException timeoutException = assertThrows(CompletionException.class, timeout::join);
        HueSyncConnectionException timeoutCause = assertInstanceOf(HueSyncConnectionException.class,
                timeoutException.getCause());
        assertInstanceOf(TimeoutException.class, timeoutCause.getInnerException());

        CompletableFuture<?> cancelled = assertInstanceOf(CompletableFuture.class,
                put.invoke(connection, "device", "{\"name\":\"Living Room\"}"));
        assertTrue(cancelled.cancel(true));
        verify(request).abort(any());
    }

    private void setConnectionField(HueSyncConnection connection, String name, Object value) throws Exception {
        Field field = HueSyncConnection.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(connection, value);
    }

    @Test
    void deviceNameCommandUsesDeviceOperationAsynchronously() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        when(Objects.requireNonNull(thing).getStatus()).thenReturn(ThingStatus.ONLINE);
        ChannelUID uid = new ChannelUID(new ThingUID("huesync", "box", "test"),
                HueSyncConstants.CHANNELS.DEVICE.INFORMATION.NAME);
        Channel channel = mock(Channel.class);
        when(Objects.requireNonNull(thing).getChannel(uid)).thenReturn(channel);
        when(channel.getUID()).thenReturn(uid);
        when(connection.updateDeviceName("Living Room")).thenReturn(CompletableFuture.completedFuture(false));

        h.handleCommand(uid, new StringType("Living Room"));

        verify(connection, never()).updateDeviceName(any());
        scheduledTask(0).run();
        verify(connection).updateDeviceName("Living Room");
        verify(connection, never()).updateExecution(any());
    }

    @Test
    void executionCommandsUseExpectedPayloads() throws Exception {
        record CommandCase(String channel, Command command, String expected) {
        }
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        when(Objects.requireNonNull(thing).getStatus()).thenReturn(ThingStatus.ONLINE);
        when(connection.updateExecution(any())).thenReturn(CompletableFuture.completedFuture(false));
        List<CommandCase> cases = List.of(
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.POWER, OnOffType.ON, "{\"mode\":\"passthrough\"}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.POWER, OnOffType.OFF, "{\"mode\":\"powersave\"}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.MODE, new StringType("video"),
                        "{\"mode\":\"video\"}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.SYNCACTIVE, OnOffType.ON, "{\"syncActive\":true}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.HDMIACTIVE, OnOffType.OFF,
                        "{\"hdmiActive\":false}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.HDMISOURCE, new StringType("input2"),
                        "{\"hdmiSource\":\"input2\"}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.INTENSITY, new StringType("high"),
                        "{\"intensity\":\"high\"}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS, new QuantityType<>(120, Units.ONE),
                        "{\"brightness\":120}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER, new PercentType(40),
                        "{\"brightness\":80}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER, OnOffType.OFF,
                        "{\"syncActive\":false}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.GAME.INTENSITY, new StringType("high"),
                        "{\"game\":{\"intensity\":\"high\"}}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.GAME.BACKGROUNDLIGHTING, OnOffType.ON,
                        "{\"game\":{\"backgroundLighting\":true}}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.INTENSITY, new StringType("high"),
                        "{\"music\":{\"intensity\":\"high\"}}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.PALETTE, new StringType("neutral"),
                        "{\"music\":{\"palette\":\"neutral\"}}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.INTENSITY, new StringType("high"),
                        "{\"video\":{\"intensity\":\"high\"}}"),
                new CommandCase(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.BACKGROUNDLIGHTING, OnOffType.OFF,
                        "{\"video\":{\"backgroundLighting\":false}}"));
        for (CommandCase testCase : cases) {
            ChannelUID uid = new ChannelUID(new ThingUID("huesync", "box", "test"), testCase.channel());
            Channel channel = mock(Channel.class);
            when(Objects.requireNonNull(thing).getChannel(uid)).thenReturn(channel);
            when(channel.getUID()).thenReturn(uid);
            h.handleCommand(uid, testCase.command());
        }
        verify(connection, never()).updateExecution(any());
        for (int index = 0; index < cases.size(); index++) {
            scheduledTask(index).run();
        }
        ArgumentCaptor<ObjectNode> payloads = forClass(ObjectNode.class);
        verify(connection, times(cases.size())).updateExecution(payloads.capture());
        for (int index = 0; index < cases.size(); index++) {
            assertThat(payloads.getAllValues().get(index),
                    is(HueSyncConnection.OBJECT_MAPPER.readTree(cases.get(index).expected())));
        }
        verify(Objects.requireNonNull(mockScheduler), times(cases.size())).execute(any());
    }

    @Test
    void refreshAndUnsupportedCommandsDoNotSendUpdates() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        prepareConnection(h, connection);
        when(Objects.requireNonNull(thing).getStatus()).thenReturn(ThingStatus.ONLINE);
        ChannelUID uid = new ChannelUID(new ThingUID("huesync", "box", "test"),
                HueSyncConstants.CHANNELS.EXECUTION.POWER);
        Channel channel = mock(Channel.class);
        when(Objects.requireNonNull(thing).getChannel(uid)).thenReturn(channel);
        when(channel.getUID()).thenReturn(uid);

        h.handleCommand(uid, RefreshType.REFRESH);
        h.handleCommand(uid, new StringType("invalid"));

        verify(connection, never()).updateExecution(any());
        verify(Objects.requireNonNull(mockScheduler), never()).execute(any());
    }

    @Test
    void successfulCommandFetchesAndPublishesDeviceState() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        prepareUpdate(connection);
        prepareProperties();

        h.handleCommand(channelUID, new StringType("video"));
        verify(connection, never()).updateExecution(any());
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(connection).getDetailedDeviceInfo();
        verify(connection).getHdmiInfo();
        verify(connection).getExecutionInfo();
        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("passthrough"));
        verify(Objects.requireNonNull(callback)).stateUpdated(
                new ChannelUID(channelUID.getThingUID(), HueSyncConstants.CHANNELS.EXECUTION.POWER), OnOffType.ON);
    }

    @Test
    void futureSyncModePublishesRawModeAndUndefinedIntensity() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        prepareUpdate(connection);
        prepareProperties();
        HueSyncExecution execution = new HueSyncExecution();
        execution.setMode("futureMode");
        execution.syncActive = true;
        execution.hdmiSource = "input1";
        when(connection.getExecutionInfo()).thenReturn(execution);

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("futureMode"));
        verify(Objects.requireNonNull(callback)).stateUpdated(
                new ChannelUID(channelUID.getThingUID(), HueSyncConstants.CHANNELS.EXECUTION.INTENSITY),
                UnDefType.UNDEF);
        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
    }

    @Test
    void ambientModePublishesModeAndUndefinedIntensity() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        prepareUpdate(connection);
        prepareProperties();
        HueSyncExecution execution = new HueSyncExecution();
        execution.setMode("ambient");
        execution.syncActive = true;
        execution.hdmiActive = true;
        execution.hdmiSource = "input1";
        when(connection.getExecutionInfo()).thenReturn(execution);

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("ambient"));
        verify(Objects.requireNonNull(callback)).stateUpdated(
                new ChannelUID(channelUID.getThingUID(), HueSyncConstants.CHANNELS.EXECUTION.INTENSITY),
                UnDefType.UNDEF);
        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
    }

    @Test
    void executionStateConverterMapsDeviceData() {
        HueSyncExecution execution = Objects.requireNonNull(HueSyncConnection.OBJECT_MAPPER.readValue(
                "{\"mode\":\"music\",\"syncActive\":true,\"hdmiActive\":true,\"hdmiSource\":\"input2\",\"brightness\":100,"
                        + "\"game\":{\"intensity\":\"high\",\"backgroundLighting\":true},"
                        + "\"music\":{\"intensity\":\"moderate\",\"palette\":\"neutral\"},"
                        + "\"video\":{\"intensity\":\"subtle\",\"backgroundLighting\":false}}",
                HueSyncExecution.class));

        assertThat(HueSyncHandler.StateConverter.executionStates(execution), is(List.of(
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MODE, new StringType("music")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.POWER, OnOffType.ON),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.INTENSITY,
                        new StringType("moderate")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.SYNCACTIVE, OnOffType.ON),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.HDMIACTIVE, OnOffType.ON),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.HDMISOURCE,
                        new StringType("input2")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS, new DecimalType(100)),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER, OnOffType.ON),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.BRIGHTNESS_DIMMER,
                        new PercentType(50)),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.GAME.INTENSITY,
                        new StringType("high")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.GAME.BACKGROUNDLIGHTING,
                        OnOffType.ON),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.INTENSITY,
                        new StringType("moderate")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.MUSIC.PALETTE,
                        new StringType("neutral")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.INTENSITY,
                        new StringType("subtle")),
                new HueSyncHandler.ChannelState(HueSyncConstants.CHANNELS.EXECUTION.VIDEO.BACKGROUNDLIGHTING,
                        OnOffType.OFF))));
    }

    @Test
    void unsuccessfulCommandDoesNotScheduleUpdate() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, false);

        h.handleCommand(channelUID, new StringType("video"));

        scheduledTask(0).run();
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
    }

    @Test
    void commandsWaitForAsyncCompletionInOrder() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        CompletableFuture<Boolean> first = new CompletableFuture<>();
        when(connection.updateExecution(any())).thenReturn(first).thenReturn(CompletableFuture.completedFuture(false));

        h.handleCommand(channelUID, new StringType("video"));
        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();

        verify(connection, times(1)).updateExecution(any());
        assertFalse(first.isDone());
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
        first.complete(true);
        scheduledTask(2).run();
        verify(connection, times(2)).updateExecution(any());
    }

    @Test
    void disposeCancelsInFlightAsyncRequest() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        CompletableFuture<Boolean> request = new CompletableFuture<>();
        when(connection.updateExecution(any())).thenReturn(request);

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        assertFalse(request.isDone());
        h.dispose();
        scheduledTask(1).run();

        assertTrue(request.isCancelled());
        verify(connection).dispose();
        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());
        verify(Objects.requireNonNull(mockScheduler), times(2)).execute(any());
    }

    @Test
    void pollingFailureCancelsInFlightCommandAndSchedulesRecovery() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        CompletableFuture<Boolean> request = new CompletableFuture<>();
        when(connection.updateExecution(any())).thenReturn(request);
        when(connection.getDetailedDeviceInfo()).thenThrow(new HueSyncConnectionException("unavailable"));

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        Method requestUpdate = HueSyncHandler.class.getDeclaredMethod("requestUpdate", long.class, boolean.class);
        requestUpdate.setAccessible(true);
        requestUpdate.invoke(h, 0L, false);
        scheduledTask(1).run();
        scheduledTask(2).run();

        assertTrue(request.isCancelled());
        ArgumentCaptor<ThingStatusInfo> statusCaptor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.OFFLINE));
        verify(Objects.requireNonNull(mockScheduler), times(4)).execute(any());
    }

    @Test
    void rejectedUpdateCanBeScheduledAfterNextCommand() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        prepareUpdate(connection);
        prepareProperties();
        doNothing().doThrow(new RejectedExecutionException()).doNothing().doNothing()
                .when(Objects.requireNonNull(mockScheduler)).execute(any());

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(2).run();
        scheduledTask(3).run();
        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("passthrough"));
    }

    @Test
    void disposeDoesNotWaitForRunningCommandOrPublishItsResult() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(connection.updateExecution(any())).thenAnswer(invocation -> {
            started.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Command was not released");
            }
            return CompletableFuture.completedFuture(true);
        });

        h.handleCommand(channelUID, new StringType("video"));
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> command = executor.submit(scheduledTask(0));
            try {
                assertTrue(started.await(5, TimeUnit.SECONDS));
                executor.submit(h::dispose).get(5, TimeUnit.SECONDS);
            } finally {
                release.countDown();
            }
            command.get(5, TimeUnit.SECONDS);
        }

        verify(connection).dispose();
        verify(Objects.requireNonNull(mockScheduler), times(1)).execute(any());
        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());
    }

    @Test
    void commandFailureAfterReinitializationIsIgnored() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        when(connection.updateExecution(any())).thenAnswer(invocation -> {
            h.dispose();
            h.initialize();
            return CompletableFuture.failedFuture(new HueSyncConnectionException("stale failure"));
        });

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();

        verify(Objects.requireNonNull(thing), never()).setStatusInfo(any());
        verify(Objects.requireNonNull(mockScheduler), times(2)).execute(any());
    }

    @Test
    void commandQueueIsBoundedAndAcceptsCommandsAfterDraining() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, false);
        when(Objects.requireNonNull(thing).getUID()).thenReturn(channelUID.getThingUID());

        for (int index = 0; index < 65; index++) {
            h.handleCommand(channelUID, new StringType("video"));
        }
        for (int index = 0; index < 64; index++) {
            scheduledTask(index).run();
        }
        verify(connection, times(64)).updateExecution(any());

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(64).run();
        verify(connection, times(65)).updateExecution(any());
    }

    @Test
    void commandFailureRestartsPollingAndAcceptsCommandsAfterRecovery() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        when(connection.updateExecution(any()))
                .thenReturn(CompletableFuture.failedFuture(new HueSyncConnectionException("unavailable")))
                .thenReturn(CompletableFuture.completedFuture(false));

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        ArgumentCaptor<ThingStatusInfo> statusCaptor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.OFFLINE));

        when(connection.isRegistered()).thenReturn(true);
        when(Objects.requireNonNull(thing).getConfiguration())
                .thenReturn(new Configuration(Map.of("statusUpdateInterval", 10)));
        scheduledTask(1).run();
        ArgumentCaptor<Runnable> poll = forClass(Runnable.class);
        verify(Objects.requireNonNull(mockScheduler)).scheduleWithFixedDelay(poll.capture(), eq(10L), eq(10L),
                eq(TimeUnit.SECONDS));
        prepareUpdate(connection);
        prepareProperties();
        poll.getValue().run();
        scheduledTask(2).run();
        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("passthrough"));

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(3).run();
        verify(connection, times(2)).updateExecution(any());
        verify(Objects.requireNonNull(thing), times(2)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.ONLINE));
    }

    @Test
    void commandDuringUpdateDiscardsOldResultAndFetchesAgain() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        HueSyncDeviceDetailed detailed = prepareUpdate(connection);
        prepareProperties();
        AtomicInteger calls = new AtomicInteger();
        when(connection.getDetailedDeviceInfo()).thenAnswer(invocation -> {
            if (calls.getAndIncrement() == 0) {
                h.handleCommand(channelUID, new StringType("video"));
                scheduledTask(2).run();
            }
            return detailed;
        });

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(connection, times(2)).getDetailedDeviceInfo();
        verify(Objects.requireNonNull(callback), times(1)).stateUpdated(channelUID, new StringType("passthrough"));
        verify(Objects.requireNonNull(mockScheduler), times(3)).execute(any());
    }

    @Test
    void updateFinishingDuringCommandWaitsForPostCommandRefresh() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        prepareUpdate(connection);
        prepareProperties();
        Method requestUpdate = HueSyncHandler.class.getDeclaredMethod("requestUpdate", long.class, boolean.class);
        requestUpdate.setAccessible(true);
        requestUpdate.invoke(h, 0L, false);
        when(connection.updateExecution(any())).thenAnswer(invocation -> {
            scheduledTask(0).run();
            return CompletableFuture.completedFuture(true);
        });

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(1).run();

        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());
        scheduledTask(2).run();
        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("passthrough"));
    }

    @Test
    void updateFinishingAfterDisposeDoesNotPublish() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        HueSyncDeviceDetailed detailed = prepareUpdate(connection);
        when(connection.getDetailedDeviceInfo()).thenAnswer(invocation -> {
            h.dispose();
            return detailed;
        });

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());
    }

    @Test
    void commandFailureInvalidatesUpdateAlreadyInProgress() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        HueSyncDeviceDetailed detailed = new HueSyncDeviceDetailed();
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenReturn(new HueSyncExecution());
        when(connection.updateExecution(any())).thenReturn(CompletableFuture.completedFuture(true))
                .thenReturn(CompletableFuture.failedFuture(new HueSyncConnectionException("unavailable")));
        when(connection.getDetailedDeviceInfo()).thenAnswer(invocation -> {
            h.handleCommand(channelUID, new StringType("video"));
            scheduledTask(2).run();
            return detailed;
        });

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        verify(Objects.requireNonNull(callback), never()).stateUpdated(any(), any());
        verify(Objects.requireNonNull(mockScheduler), times(4)).execute(any());
    }

    @Test
    void failedUpdateRestartsPollingAndRecovers() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        when(connection.getDetailedDeviceInfo()).thenThrow(new HueSyncConnectionException("unavailable"))
                .thenReturn(new HueSyncDeviceDetailed());

        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();
        scheduledTask(1).run();

        ArgumentCaptor<ThingStatusInfo> statusCaptor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.OFFLINE));
        ArgumentCaptor<Runnable> executions = forClass(Runnable.class);
        verify(Objects.requireNonNull(mockScheduler), times(3)).execute(executions.capture());
        when(connection.isRegistered()).thenReturn(true);
        when(Objects.requireNonNull(thing).getConfiguration())
                .thenReturn(new Configuration(Map.of("statusUpdateInterval", 10)));
        executions.getAllValues().get(2).run();

        ArgumentCaptor<Runnable> poll = forClass(Runnable.class);
        verify(Objects.requireNonNull(mockScheduler)).scheduleWithFixedDelay(poll.capture(), eq(10L), eq(10L),
                eq(TimeUnit.SECONDS));
        prepareUpdate(connection);
        prepareProperties();
        poll.getValue().run();
        executions = forClass(Runnable.class);
        verify(Objects.requireNonNull(mockScheduler), times(4)).execute(executions.capture());
        executions.getAllValues().get(3).run();

        verify(Objects.requireNonNull(callback)).stateUpdated(channelUID, new StringType("passthrough"));
        verify(Objects.requireNonNull(thing), times(2)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.ONLINE));
    }

    @Test
    void commandFailureDiscardsCommandsWaitingOnOldConnection() throws Exception {
        HueSyncHandler h = Objects.requireNonNull(handler);
        HueSyncDeviceConnection connection = mock(HueSyncDeviceConnection.class);
        ChannelUID channelUID = prepareCommand(h, connection, true);
        when(connection.updateExecution(any()))
                .thenReturn(CompletableFuture.failedFuture(new HueSyncConnectionException("unavailable")));

        h.handleCommand(channelUID, new StringType("video"));
        h.handleCommand(channelUID, new StringType("video"));
        scheduledTask(0).run();

        verify(connection, times(1)).updateExecution(any());
        ArgumentCaptor<ThingStatusInfo> statusCaptor = forClass(ThingStatusInfo.class);
        verify(Objects.requireNonNull(thing)).setStatusInfo(statusCaptor.capture());
        assertThat(statusCaptor.getValue().getStatus(), is(ThingStatus.OFFLINE));
        verify(Objects.requireNonNull(mockScheduler), times(2)).execute(any());
    }

    private ChannelUID prepareCommand(HueSyncHandler h, HueSyncDeviceConnection connection, boolean success)
            throws Exception {
        prepareConnection(h, connection);
        ChannelUID channelUID = new ChannelUID(new ThingUID("huesync", "box", "test"),
                HueSyncConstants.CHANNELS.EXECUTION.MODE);
        Channel channel = mock(Channel.class);
        when(Objects.requireNonNull(thing).getStatus()).thenReturn(ThingStatus.ONLINE);
        when(Objects.requireNonNull(thing).getChannel(channelUID)).thenReturn(channel);
        when(channel.getUID()).thenReturn(channelUID);
        when(connection.updateExecution(any())).thenReturn(CompletableFuture.completedFuture(success));
        return channelUID;
    }

    private void prepareConnection(HueSyncHandler h, HueSyncDeviceConnection connection) throws Exception {
        injectScheduler(h);
        Field connectionField = HueSyncHandler.class.getDeclaredField("connection");
        connectionField.setAccessible(true);
        connectionField.set(h, connection);
        Field deviceInfoField = HueSyncHandler.class.getDeclaredField("deviceInfo");
        deviceInfoField.setAccessible(true);
        deviceInfoField.set(h, new HueSyncDevice());
    }

    private HueSyncDeviceDetailed prepareUpdate(HueSyncDeviceConnection connection) throws Exception {
        HueSyncDeviceDetailed detailed = new HueSyncDeviceDetailed();
        detailed.name = "Test";
        detailed.deviceType = "HSB1";
        detailed.uniqueId = "123";
        detailed.firmwareVersion = "1";
        detailed.wifiState = "lan";
        detailed.ipAddress = "127.0.0.1";
        HueSyncExecution execution = new HueSyncExecution();
        execution.setMode("passthrough");
        execution.hdmiActive = true;
        execution.hdmiSource = "input1";
        when(connection.getDetailedDeviceInfo()).thenReturn(detailed);
        when(connection.getHdmiInfo()).thenReturn(new HueSyncHdmi());
        when(connection.getExecutionInfo()).thenReturn(execution);
        when(Objects.requireNonNull(thing).getUID()).thenReturn(new ThingUID("huesync", "box", "test"));
        return detailed;
    }

    private void prepareProperties() {
        when(Objects.requireNonNull(thing).getProperties())
                .thenReturn(Map.of(Thing.PROPERTY_FIRMWARE_VERSION, "1", "apiVersion", "0"));
    }

    private Runnable scheduledTask(int index) {
        ArgumentCaptor<Runnable> captor = forClass(Runnable.class);
        verify(Objects.requireNonNull(mockScheduler), atLeast(index + 1)).execute(captor.capture());
        return captor.getAllValues().get(index);
    }

    private void injectScheduler(HueSyncHandler h) throws Exception {
        Field schedulerField = BaseThingHandler.class.getDeclaredField("scheduler");
        schedulerField.setAccessible(true);
        schedulerField.set(h, mockScheduler);
    }

    private HueSyncExceptionHandler getExceptionHandler(HueSyncHandler h) throws Exception {
        Field field = HueSyncHandler.class.getDeclaredField("exceptionHandler");
        field.setAccessible(true);
        return (HueSyncExceptionHandler) Objects.requireNonNull(field.get(h));
    }

    private void invokeHandleConnection(HueSyncHandler h, HueSyncDeviceConnection connection) throws Exception {
        Method handleConnection = HueSyncHandler.class.getDeclaredMethod("handleConnection", long.class,
                HueSyncDeviceConnection.class);
        handleConnection.setAccessible(true);
        handleConnection.invoke(h, 0L, connection);
    }
}
