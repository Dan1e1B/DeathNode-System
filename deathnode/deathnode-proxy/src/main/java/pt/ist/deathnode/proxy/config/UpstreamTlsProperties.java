package pt.ist.deathnode.proxy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * TLS settings for the proxy's outbound connection to the upstream server.
 */
@ConfigurationProperties(prefix = "proxy.upstream.tls")
public class UpstreamTlsProperties {

	private boolean enabled = false;
	private final Store truststore = new Store();
	private final Store keystore = new Store();

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public Store getTruststore() {
		return truststore;
	}

	public Store getKeystore() {
		return keystore;
	}

	public static class Store {
		private String path = "";
		private String password = "";

		public String getPath() {
			return path;
		}

		public void setPath(String path) {
			this.path = path;
		}

		public String getPassword() {
			return password;
		}

		public void setPassword(String password) {
			this.password = password;
		}
	}
}
