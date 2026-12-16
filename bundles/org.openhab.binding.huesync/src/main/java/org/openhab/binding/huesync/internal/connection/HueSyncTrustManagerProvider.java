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
import java.io.InputStream;
import java.net.Socket;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collection;

import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.io.net.http.TlsTrustManagerProvider;

/**
 * Provides a trust manager for the Hue HDMI Sync Box CA certificates.
 * 
 * @author Patrik Gfeller - Initial Contribution
 * @author Rouven Weiler - Validate the Sync Box certificate chain against the bundled CA
 */
@NonNullByDefault
public class HueSyncTrustManagerProvider implements TlsTrustManagerProvider {
    private static final String CA_CERTIFICATE = "/hsb_cacert.pem";
    private final String host;
    private final Integer port;

    private final X509ExtendedTrustManager trustManager;

    public HueSyncTrustManagerProvider(String host, Integer port) throws IOException, CertificateException {
        this(host, port, null);
    }

    public HueSyncTrustManagerProvider(String host, Integer port, @Nullable String deviceId)
            throws IOException, CertificateException {
        if (deviceId != null && !deviceId.matches("[0-9A-Fa-f]{12}")) {
            throw new CertificateException("Device ID must contain exactly 12 hexadecimal characters");
        }
        X509ExtendedTrustManager delegate = loadTrustManager();
        this.trustManager = deviceId == null ? delegate : new DeviceIdentityTrustManager(delegate, deviceId);
        this.port = port;
        this.host = host;
    }

    @Override
    public String getHostName() {
        return this.host + ":" + this.port;
    }

    @Override
    public X509ExtendedTrustManager getTrustManager() {
        return this.trustManager;
    }

    private static X509ExtendedTrustManager loadTrustManager() throws IOException, CertificateException {
        try (InputStream input = HueSyncTrustManagerProvider.class.getResourceAsStream(CA_CERTIFICATE)) {
            return createTrustManager(input);
        }
    }

    private static X509ExtendedTrustManager createTrustManager(@Nullable InputStream input)
            throws IOException, CertificateException {
        if (input == null) {
            throw new CertificateException("Certificate resource not found: " + CA_CERTIFICATE);
        }
        Collection<? extends Certificate> certificates = CertificateFactory.getInstance("X.509")
                .generateCertificates(input);
        if (certificates.isEmpty()) {
            throw new CertificateException("No certificates found in " + CA_CERTIFICATE);
        }
        try {
            KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
            keyStore.load(null, null);
            int index = 0;
            for (Certificate certificate : certificates) {
                keyStore.setCertificateEntry("cert-" + index++, certificate);
            }
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(keyStore);
            for (TrustManager candidate : factory.getTrustManagers()) {
                if (candidate instanceof X509ExtendedTrustManager manager) {
                    return manager;
                }
            }
            throw new CertificateException("No X509ExtendedTrustManager available");
        } catch (KeyStoreException | NoSuchAlgorithmException e) {
            throw new CertificateException("Unable to load Sync Box CA certificates", e);
        }
    }

    /** Applies the device ID check after the standard chain and endpoint checks. */
    private static final class DeviceIdentityTrustManager extends X509ExtendedTrustManager {
        private final X509ExtendedTrustManager delegate;
        private final String deviceId;

        private DeviceIdentityTrustManager(X509ExtendedTrustManager delegate, String deviceId) {
            this.delegate = delegate;
            this.deviceId = deviceId;
        }

        @Override
        public void checkClientTrusted(X509Certificate @Nullable [] chain, @Nullable String authType)
                throws CertificateException {
            delegate.checkClientTrusted(chain, authType);
        }

        @Override
        public void checkClientTrusted(X509Certificate @Nullable [] chain, @Nullable String authType,
                @Nullable Socket socket) throws CertificateException {
            delegate.checkClientTrusted(chain, authType, socket);
        }

        @Override
        public void checkClientTrusted(X509Certificate @Nullable [] chain, @Nullable String authType,
                @Nullable SSLEngine engine) throws CertificateException {
            delegate.checkClientTrusted(chain, authType, engine);
        }

        @Override
        public void checkServerTrusted(X509Certificate @Nullable [] chain, @Nullable String authType)
                throws CertificateException {
            delegate.checkServerTrusted(chain, authType);
            checkDeviceId(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate @Nullable [] chain, @Nullable String authType,
                @Nullable Socket socket) throws CertificateException {
            delegate.checkServerTrusted(chain, authType, socket);
            checkDeviceId(chain);
        }

        @Override
        public void checkServerTrusted(X509Certificate @Nullable [] chain, @Nullable String authType,
                @Nullable SSLEngine engine) throws CertificateException {
            delegate.checkServerTrusted(chain, authType, engine);
            checkDeviceId(chain);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return delegate.getAcceptedIssuers();
        }

        private void checkDeviceId(X509Certificate @Nullable [] chain) throws CertificateException {
            if (chain == null || chain.length == 0) {
                throw new CertificateException("Missing Sync Box certificate");
            }
            try {
                LdapName subject = new LdapName(chain[0].getSubjectX500Principal().getName());
                String commonName = null;
                for (Rdn rdn : subject.getRdns()) {
                    Attribute attribute = rdn.toAttributes().get("CN");
                    if (attribute != null) {
                        if (commonName != null || attribute.size() != 1) {
                            throw new CertificateException("Multiple certificate common names");
                        }
                        Object value = attribute.get();
                        if (!(value instanceof String name)) {
                            throw new CertificateException("Invalid certificate common name");
                        }
                        commonName = name;
                    }
                }
                if (!deviceId.equalsIgnoreCase(commonName)) {
                    throw new CertificateException("Sync Box certificate does not match configured device ID");
                }
            } catch (NamingException exception) {
                throw new CertificateException("Invalid Sync Box certificate subject", exception);
            }
        }
    }
}
