package pt.ist.deathnode.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Admin/provisioning settings for the DeathNode server.
 */
@ConfigurationProperties(prefix = "deathnode.admin")
public class DeathNodeAdminProperties {

	/**
	 * Shared secret token for admin endpoints.
	 *
	 * <p>Requests must provide the same value via {@code X-Admin-Token}.
	 */
	private String token = "";

	public String getToken() {
		return token;
	}

	public void setToken(String token) {
		this.token = token;
	}
}
