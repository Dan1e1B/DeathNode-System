package pt.ist.deathnode.proxy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for optional proxy admin endpoints.
 *
 * <p>When enabled, admin endpoints require {@code X-Admin-Token} to match the configured token.
 */
@ConfigurationProperties(prefix = "proxy.admin")
public class ProxyAdminProperties {

	private boolean enabled = false;
	private String token = "";

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getToken() {
		return token;
	}

	public void setToken(String token) {
		this.token = token;
	}
}
