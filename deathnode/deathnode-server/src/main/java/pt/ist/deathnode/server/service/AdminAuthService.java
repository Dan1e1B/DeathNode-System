package pt.ist.deathnode.server.service;

import org.springframework.stereotype.Service;

import pt.ist.deathnode.server.config.DeathNodeAdminProperties;

/**
 * Shared-secret auth for server provisioning endpoints.
 */
@Service
public class AdminAuthService {

	private final DeathNodeAdminProperties adminProperties;

	public AdminAuthService(DeathNodeAdminProperties adminProperties) {
		this.adminProperties = adminProperties;
	}

	public void requireAdminToken(String token) {
		String expected = adminProperties.getToken();
		if (expected == null || expected.isBlank()) {
			throw new IllegalStateException("deathnode.admin.token is not configured");
		}
		if (token == null || !expected.equals(token)) {
			throw new SecurityException("invalid admin token");
		}
	}
}
