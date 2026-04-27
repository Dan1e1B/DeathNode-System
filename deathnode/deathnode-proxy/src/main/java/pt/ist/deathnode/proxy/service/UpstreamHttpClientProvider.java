package pt.ist.deathnode.proxy.service;

import java.io.FileInputStream;
import java.net.http.HttpClient;
import java.security.KeyStore;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import org.springframework.stereotype.Service;

import pt.ist.deathnode.proxy.config.UpstreamTlsProperties;

/**
 * Builds the {@link HttpClient} used to call the upstream server.
 *
 * <p>If TLS is enabled, the client is configured with:
 * <ul>
 *   <li>a truststore (to validate the upstream server certificate)</li>
 *   <li>an optional keystore (to present a client certificate for mTLS)</li>
 * </ul>
 */
@Service
public class UpstreamHttpClientProvider {

	private final HttpClient httpClient;

	public UpstreamHttpClientProvider(UpstreamTlsProperties tls) {
		this.httpClient = build(tls);
	}

	public HttpClient get() {
		return httpClient;
	}

	private static HttpClient build(UpstreamTlsProperties tls) {
		HttpClient.Builder builder = HttpClient.newBuilder();
		builder.connectTimeout(java.time.Duration.ofSeconds(3));
		if (!tls.isEnabled()) {
			return builder.build();
		}

		try {
			SSLContext ctx = buildSslContext(tls);
			return builder.sslContext(ctx).build();
		} catch (Exception e) {
			throw new IllegalStateException("Failed to configure upstream TLS: " + e.getMessage(), e);
		}
	}

	private static SSLContext buildSslContext(UpstreamTlsProperties tls) throws Exception {
		KeyStore trustStore = KeyStore.getInstance("PKCS12");
		try (FileInputStream in = new FileInputStream(tls.getTruststore().getPath())) {
			trustStore.load(in, tls.getTruststore().getPassword().toCharArray());
		}

		TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
		tmf.init(trustStore);

		KeyManagerFactory kmf = null;
		String keyStorePath = tls.getKeystore().getPath();
		String keyStorePassword = tls.getKeystore().getPassword();
		if (keyStorePath != null && !keyStorePath.isBlank()) {
			KeyStore keyStore = KeyStore.getInstance("PKCS12");
			try (FileInputStream in = new FileInputStream(keyStorePath)) {
				keyStore.load(in, keyStorePassword.toCharArray());
			}
			kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
			kmf.init(keyStore, keyStorePassword.toCharArray());
		}

		SSLContext ctx = SSLContext.getInstance("TLS");
		ctx.init(kmf == null ? null : kmf.getKeyManagers(), tmf.getTrustManagers(), null);
		return ctx;
	}
}
