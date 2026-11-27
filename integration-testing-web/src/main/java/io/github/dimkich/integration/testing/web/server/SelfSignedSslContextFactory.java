package io.github.dimkich.integration.testing.web.server;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import lombok.SneakyThrows;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds TLS contexts with self-signed certificates for embedded test servers.
 * <p>
 * Generating a key pair and a certificate is noticeably slower than building an
 * {@link SslContext} from it, so the certificate is reused by every context of the JVM, while the
 * {@link SslContext} itself is built per server.
 */
final class SelfSignedSslContextFactory {
    private static final Map<String, SelfSignedCertificate> CERTIFICATES = new ConcurrentHashMap<>();

    private SelfSignedSslContextFactory() {
    }

    /**
     * Creates a server TLS context for the given bind host.
     *
     * @param host host the server is bound to
     * @return TLS context with a self-signed certificate
     */
    @SneakyThrows
    static SslContext create(String host) {
        SelfSignedCertificate certificate = CERTIFICATES.computeIfAbsent(host,
                SelfSignedSslContextFactory::newCertificate);
        return SslContextBuilder.forServer(certificate.certificate(), certificate.privateKey()).build();
    }

    @SneakyThrows
    private static SelfSignedCertificate newCertificate(String host) {
        SelfSignedCertificate certificate = new SelfSignedCertificate(host);
        certificate.certificate().deleteOnExit();
        certificate.privateKey().deleteOnExit();
        return certificate;
    }
}
