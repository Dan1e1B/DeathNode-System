package pt.ist.deathnode.server.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pt.ist.deathnode.server.controller.dto.NodeDto;
import pt.ist.deathnode.server.model.Node;
import pt.ist.deathnode.server.service.AdminAuthService;
import pt.ist.deathnode.server.service.NodeService;

/**
 * node bootstrap api.
 *
 * <p>registers a node id with its public key (pem) and fingerprint so the server
 * can verify submitted envelopes.
 */
@RestController
@RequestMapping("/nodes")
@ConditionalOnProperty(name = "deathnode.node-material-api.enabled", havingValue = "true")
public class NodeController {

	private final NodeService nodeService;
	private final AdminAuthService adminAuthService;

	public NodeController(NodeService nodeService, AdminAuthService adminAuthService) {
		this.nodeService = nodeService;
		this.adminAuthService = adminAuthService;
	}

	/**
	 * registers or updates a node's verification material.
	 */
	@PostMapping
	public ResponseEntity<?> register(
			@RequestBody NodeDto req,
			@RequestHeader(name = "X-Admin-Token", required = false) String token
	) {
		// If a provisioning token is configured, require it to prevent public key poisoning.
		try {
			adminAuthService.requireAdminToken(token);
		} catch (IllegalStateException ignored) {
			// token not configured: allow in dev setups
		} catch (SecurityException se) {
			return ResponseEntity.status(401).build();
		}

		if (req.nodeId() <= 0) {
			return ResponseEntity.badRequest().build();
		}
		if (req.pubKeyFingerprint() == null || req.pubKeyFingerprint().isBlank()) {
			return ResponseEntity.badRequest().build();
		}
		if (req.publicKeyPem() == null || req.publicKeyPem().isBlank()) {
			return ResponseEntity.badRequest().build();
		}

		Node node = new Node(req.nodeId(), req.pubKeyFingerprint(), req.publicKeyPem());
		nodeService.upsert(node);
		return ResponseEntity.ok(req);
	}

	/**
	 * retrieves a node's verification material.
	 */
	@GetMapping("/{nodeId}")
	public ResponseEntity<NodeDto> get(@PathVariable("nodeId") long nodeId) {
		return nodeService.get(nodeId)
				.map(n -> ResponseEntity.ok(new NodeDto(n.getNodeId(), n.getPubKeyFingerprint(), n.getPublicKeyPem())))
				.orElseGet(() -> ResponseEntity.notFound().build());
	}
}
