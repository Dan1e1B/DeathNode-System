package pt.ist.deathnode.server.controller;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import pt.ist.deathnode.crypto.utils.CryptoUtils;
import pt.ist.deathnode.server.controller.dto.NodeDto;
import pt.ist.deathnode.server.crypto.PemKeyParser;
import pt.ist.deathnode.server.model.Node;
import pt.ist.deathnode.server.service.AdminAuthService;
import pt.ist.deathnode.server.service.NodeService;

/**
 * Admin-only provisioning endpoints.
 *
 * <p>Imports node public keys from a PKCS#12 truststore created by `scripts/generate-truststore.ps1`.
 * Each node certificate should be stored under an alias that includes the numeric node id
 * (e.g. `node-1`).
 *
 * <p>For backwards compatibility, this endpoint also accepts the legacy zip bundle containing
 * `*.pub.pem` files (filenames must include the numeric node id, e.g. `1.pub.pem`).
 */
@RestController
@RequestMapping("/admin/nodes")
public class AdminNodeProvisioningController {

	private static final Logger log = LoggerFactory.getLogger(AdminNodeProvisioningController.class);

	private static final Pattern NODE_ID_PATTERN = Pattern.compile("(\\d+)");

	private record ImportResult(int imported, List<NodeDto> nodes) {
	}

	private final AdminAuthService adminAuthService;
	private final NodeService nodeService;

	public AdminNodeProvisioningController(AdminAuthService adminAuthService, NodeService nodeService) {
		this.adminAuthService = adminAuthService;
		this.nodeService = nodeService;
	}

	@PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> importNodes(
			@RequestPart("truststore") MultipartFile truststore,
			@RequestParam(name = "storePassword", required = false) String storePassword,
			@RequestHeader(name = "X-Admin-Token", required = false) String token
	) throws Exception {
		log.info("/admin/nodes/import called: fileName={} size={}B", 
				truststore == null ? null : truststore.getOriginalFilename(),
				truststore == null ? null : truststore.getSize());
		try {
			adminAuthService.requireAdminToken(token);
		} catch (SecurityException se) {
			log.warn("/admin/nodes/import denied: {}", se.getMessage());
			return ResponseEntity.status(401).body(new ErrorResponse("DENIED", se.getMessage()));
		} catch (IllegalStateException ise) {
			log.warn("/admin/nodes/import misconfigured: {}", ise.getMessage());
			return ResponseEntity.status(500).body(new ErrorResponse("DENIED", ise.getMessage()));
		}

		if (truststore == null || truststore.isEmpty()) {
			return ResponseEntity.badRequest().body(new ErrorResponse("REJECTED", "missing truststore file"));
		}

		byte[] zipBytes;
		try {
			zipBytes = truststore.getBytes();
		} catch (IOException e) {
			return ResponseEntity.badRequest().body(new ErrorResponse("REJECTED", "could not read uploaded file"));
		}

		String effectivePassword = (storePassword == null || storePassword.isBlank()) ? "deathnode" : storePassword;

		// Preferred: PKCS#12 truststore containing one certificate per node.
		ImportResult truststoreResult = tryImportFromPkcs12(zipBytes, effectivePassword);
		if (truststoreResult != null) {
			log.info("/admin/nodes/import OK (PKCS12): imported={}", truststoreResult.imported());
			return ResponseEntity.ok(truststoreResult);
		}

		List<NodeDto> imported = new ArrayList<>();
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.isDirectory()) {
					continue;
				}

				Long nodeId = parseNodeId(entry.getName());
				if (nodeId == null || nodeId <= 0) {
					continue;
				}

				String pem = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
				if (pem.isBlank()) {
					continue;
				}

				String fingerprint = CryptoUtils.calculateFingerprint(PemKeyParser.parseEcPublicKey(pem));
				Node node = new Node(nodeId, fingerprint, pem);
				nodeService.upsert(node);
				imported.add(new NodeDto(nodeId, fingerprint, pem));
			}
		}

		return ResponseEntity.ok(new ImportResult(imported.size(), imported));
	}

	private ImportResult tryImportFromPkcs12(byte[] bytes, String storePassword) {
		try {
			KeyStore ks = KeyStore.getInstance("PKCS12");
			ks.load(new ByteArrayInputStream(bytes), storePassword.toCharArray());

			List<NodeDto> imported = new ArrayList<>();
			Enumeration<String> aliases = ks.aliases();
			while (aliases.hasMoreElements()) {
				String alias = aliases.nextElement();
				Certificate cert = ks.getCertificate(alias);
				if (!(cert instanceof X509Certificate x509)) {
					continue;
				}

				Long nodeId = parseNodeId(alias);
				if (nodeId == null) {
					String subject = x509.getSubjectX500Principal() == null ? null : x509.getSubjectX500Principal().getName();
					nodeId = subject == null ? null : parseNodeId(subject);
				}
				if (nodeId == null || nodeId <= 0) {
					continue;
				}

				PublicKey publicKey = x509.getPublicKey();
				String fingerprint = CryptoUtils.calculateFingerprint(publicKey);
				String pem = toPemPublicKey(publicKey);

				Node node = new Node(nodeId, fingerprint, pem);
				nodeService.upsert(node);
				imported.add(new NodeDto(nodeId, fingerprint, pem));
			}

			// If it was a valid keystore but contained no usable cert entries, treat as not-a-truststore.
			if (imported.isEmpty()) {
				return null;
			}
			return new ImportResult(imported.size(), imported);
		} catch (Exception e) {
			return null;
		}
	}

	private static String toPemPublicKey(PublicKey publicKey) {
		String base64 = Base64.getMimeEncoder(64, new byte[] { '\n' }).encodeToString(publicKey.getEncoded());
		return "-----BEGIN PUBLIC KEY-----\n" + base64 + "\n-----END PUBLIC KEY-----\n";
	}

	private static Long parseNodeId(String name) {
		Matcher m = NODE_ID_PATTERN.matcher(name);
		if (!m.find()) {
			return null;
		}
		try {
			return Long.parseLong(m.group(1));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private record ErrorResponse(String status, String message) {
	}
}
