package pt.ist.deathnode.proxy.controller;

import java.time.Instant;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import pt.ist.deathnode.proxy.abuse.BanService;
import pt.ist.deathnode.proxy.config.ProxyAdminProperties;

/**
 * Optional admin endpoints for manual ban/unban.
 *
 * <p>These endpoints are disabled by default. When enabled, they require a shared secret
 * token via {@code X-Admin-Token}.
 */
@RestController
@RequestMapping("/admin")
public class ProxyAdminController {

	private record AdminResponse(String status, String message) {
		static AdminResponse ok(String message) {
			return new AdminResponse("OK", message);
		}

		static AdminResponse denied(String message) {
			return new AdminResponse("DENIED", message);
		}
	}

	private final ProxyAdminProperties adminProperties;
	private final BanService banService;

	public ProxyAdminController(ProxyAdminProperties adminProperties, BanService banService) {
		this.adminProperties = adminProperties;
		this.banService = banService;
	}

	@PostMapping(value = "/bans/{nodeId}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminResponse> ban(
			@PathVariable("nodeId") long nodeId,
			@RequestParam(name = "seconds", required = false, defaultValue = "300") long seconds,
			@RequestHeader(name = "X-Admin-Token", required = false) String token
	) {
		ResponseEntity<AdminResponse> denied = denyIfNotAllowed(token);
		if (denied != null) {
			return denied;
		}

		Instant bannedUntil = Instant.now().plusSeconds(seconds);
		banService.banUntil(nodeId, bannedUntil, "manual admin ban");
		return ResponseEntity.ok(AdminResponse.ok("banned until " + bannedUntil));
	}

	@DeleteMapping(value = "/bans/{nodeId}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<AdminResponse> unban(
			@PathVariable("nodeId") long nodeId,
			@RequestHeader(name = "X-Admin-Token", required = false) String token
	) {
		ResponseEntity<AdminResponse> denied = denyIfNotAllowed(token);
		if (denied != null) {
			return denied;
		}

		banService.unban(nodeId);
		return ResponseEntity.ok(AdminResponse.ok("unbanned"));
	}

	private ResponseEntity<AdminResponse> denyIfNotAllowed(String token) {
		if (!adminProperties.isEnabled()) {
			return ResponseEntity.status(404).body(AdminResponse.denied("admin endpoints disabled"));
		}
		String expected = adminProperties.getToken();
		if (expected == null || expected.isBlank()) {
			return ResponseEntity.status(500).body(AdminResponse.denied("proxy.admin.token is not configured"));
		}
		if (token == null || !expected.equals(token)) {
			return ResponseEntity.status(401).body(AdminResponse.denied("invalid admin token"));
		}
		return null;
	}
}
