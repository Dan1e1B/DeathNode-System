package pt.ist.deathnode.proxy.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.proxy.abuse.BanEntry;
import pt.ist.deathnode.proxy.abuse.BanService;
import pt.ist.deathnode.proxy.abuse.RateLimiterService;
import pt.ist.deathnode.proxy.config.ProxyAbuseProperties;
import pt.ist.deathnode.proxy.service.EnvelopeAuthService;
import pt.ist.deathnode.proxy.service.UpstreamHttpClientProvider;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Minimal reverse proxy for /sync.
 * Verifies the envelope signature matches the claimed node_id before forwarding.
 */
@RestController
@RequestMapping("/sync")
public class SyncProxyController {

    private static final Logger log = LoggerFactory.getLogger(SyncProxyController.class);

    private record ProxyResponse(String status, String message) {
        static ProxyResponse rejected(String message) {
            return new ProxyResponse("REJECTED", message);
        }

		static ProxyResponse banned(String message) {
			return new ProxyResponse("BANNED", message);
		}

		static ProxyResponse rateLimited(String message) {
			return new ProxyResponse("RATE_LIMITED", message);
		}
    }

    private final EnvelopeAuthService authService;
    private final BanService banService;
    private final RateLimiterService rateLimiterService;
    private final ProxyAbuseProperties abuseProperties;
    private final HttpClient httpClient;
    private final String upstreamBaseUrl;
    private final ObjectMapper objectMapper;

    public SyncProxyController(EnvelopeAuthService authService,
                               BanService banService,
                               RateLimiterService rateLimiterService,
                               ProxyAbuseProperties abuseProperties,
                               UpstreamHttpClientProvider upstreamHttpClientProvider,
                               @Value("${proxy.upstream.base-url}") String upstreamBaseUrl) {
        this.authService = authService;
        this.banService = banService;
        this.rateLimiterService = rateLimiterService;
        this.abuseProperties = abuseProperties;
        this.upstreamBaseUrl = upstreamBaseUrl;
        this.objectMapper = new ObjectMapper();
        this.httpClient = upstreamHttpClientProvider.get();
    }

    @PostMapping
    public ResponseEntity<String> post(@RequestBody SecureEnvelope envelope) {
        try {
			Long nodeId = (envelope == null || envelope.getSignature() == null) ? null : envelope.getSignature().getNodeId();
			if (nodeId == null) {
				return ResponseEntity.badRequest()
						.contentType(MediaType.APPLICATION_JSON)
                        .body(writeJson(ProxyResponse.rejected("missing signature.node_id")));
			}

            Long seqNo = (envelope.getLog() == null) ? null : envelope.getLog().getSeqNo();
            log.info("/sync POST received: nodeId={} seqNo={}", nodeId, seqNo);

			Optional<BanEntry> activeBan = banService.getActiveBan(nodeId);
			if (activeBan.isPresent()) {
                BanEntry ban = activeBan.get();
                log.info("/sync POST blocked (banned): nodeId={} bannedUntil={} reason={}",
                    nodeId, ban.getBannedUntil(), ban.getReason());
				return ResponseEntity.status(403)
						.contentType(MediaType.APPLICATION_JSON)
                        .body(writeJson(
                            ProxyResponse.banned("banned until " + ban.getBannedUntil())));
			}

			if (rateLimiterService.isEnabled() && !rateLimiterService.allowRequest(nodeId)) {
				long banSeconds = abuseProperties.getBanSeconds();
				Instant bannedUntil = Instant.now().plusSeconds(banSeconds);
				banService.banUntil(nodeId, bannedUntil, "rate limit exceeded");
                log.info("/sync POST rate limited: nodeId={} windowSeconds={} maxRequests={} -> bannedUntil={} ({}s)",
                    nodeId,
                    abuseProperties.getRateLimit().getWindowSeconds(),
                    abuseProperties.getRateLimit().getMaxRequests(),
                    bannedUntil,
                    banSeconds);
				return ResponseEntity.status(429)
						.contentType(MediaType.APPLICATION_JSON)
                        .body(writeJson(
								ProxyResponse.rateLimited("rate limit exceeded; banned for " + banSeconds + "s")));
			}

            try {
                authService.verify(envelope);
                String fingerprint = (envelope.getSignature() == null) ? null : envelope.getSignature().getPubKeyFingerprint();
                log.info("/sync POST verified: nodeId={} seqNo={} fingerprint={}", nodeId, seqNo, fingerprint);
            } catch (Exception ve) {
                String reason = ve.getMessage();
                if (reason == null || reason.isBlank()) {
                    reason = ve.toString();
                }
                log.warn("/sync POST rejected: nodeId={} seqNo={} reason={}", nodeId, seqNo, reason);
                return ResponseEntity.badRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(errorJson(reason));
            }

            log.info("/sync POST forwarding upstream: nodeId={} seqNo={}", nodeId, seqNo);

            // forward as JSON
            String json = writeJson(envelope);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamBaseUrl + "/sync"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
			log.info("/sync POST upstream response status={} for nodeId={} seqNo={}", resp.statusCode(), nodeId, seqNo);
            return ResponseEntity.status(resp.statusCode()).body(resp.body());

        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isBlank()) {
                msg = e.toString();
            }
			Long nodeId = (envelope == null || envelope.getSignature() == null) ? null : envelope.getSignature().getNodeId();
			Long seqNo = (envelope == null || envelope.getLog() == null) ? null : envelope.getLog().getSeqNo();
			log.warn("/sync POST rejected: nodeId={} seqNo={} reason={}", nodeId, seqNo, msg);
            return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorJson(msg));
        }
    }

    @GetMapping("/{nodeId}")
    public ResponseEntity<String> pull(
            @PathVariable("nodeId") long nodeId,
            @RequestParam(name = "afterSeq", required = false, defaultValue = "-1") long afterSeq,
            @RequestParam(name = "limit", required = false, defaultValue = "500") int limit
    ) {
        try {
            log.info("/sync/{} GET afterSeq={} limit={} -> forwarding upstream", nodeId, afterSeq, limit);
            Optional<BanEntry> activeBan = banService.getActiveBan(nodeId);
            if (activeBan.isPresent()) {
				BanEntry ban = activeBan.get();
				log.info("/sync/{} GET blocked (banned): bannedUntil={} reason={}", nodeId, ban.getBannedUntil(), ban.getReason());
                return ResponseEntity.status(403)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(objectMapper.writeValueAsString(
							ProxyResponse.banned("banned until " + ban.getBannedUntil())));
            }

            String query = "afterSeq=" + URLEncoder.encode(Long.toString(afterSeq), StandardCharsets.UTF_8)
                    + "&limit=" + URLEncoder.encode(Integer.toString(limit), StandardCharsets.UTF_8);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamBaseUrl + "/sync/" + nodeId + "?" + query))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
			log.info("/sync/{} GET upstream response status={}", nodeId, resp.statusCode());
            return ResponseEntity.status(resp.statusCode()).body(resp.body());
        } catch (Exception e) {
			log.warn("/sync/{} GET upstream error: {}", nodeId, e.toString());
            return ResponseEntity.status(502)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorJson("upstream error: " + e.getMessage()));
        }
    }

    @GetMapping("/{nodeId}/head")
    public ResponseEntity<String> head(@PathVariable("nodeId") long nodeId) {
        try {
            log.info("/sync/{}/head GET -> forwarding upstream", nodeId);
            Optional<BanEntry> activeBan = banService.getActiveBan(nodeId);
            if (activeBan.isPresent()) {
				BanEntry ban = activeBan.get();
				log.info("/sync/{}/head GET blocked (banned): bannedUntil={} reason={}", nodeId, ban.getBannedUntil(), ban.getReason());
                return ResponseEntity.status(403)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(objectMapper.writeValueAsString(
							ProxyResponse.banned("banned until " + ban.getBannedUntil())));
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamBaseUrl + "/sync/" + nodeId + "/head"))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            log.info("/sync/{}/head GET upstream response status={}", nodeId, resp.statusCode());
            return ResponseEntity.status(resp.statusCode()).body(resp.body());
        } catch (Exception e) {
            log.warn("/sync/{}/head GET upstream error: {}", nodeId, e.toString());
            return ResponseEntity.status(502)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorJson("upstream error: " + e.getMessage()));
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("json serialization failed", e);
        }
    }

    private String errorJson(String message) {
        try {
            return objectMapper.writeValueAsString(ProxyResponse.rejected(message));
        } catch (JsonProcessingException e) {
            String safe = escapeJsonString(message);
            return "{\"status\":\"REJECTED\",\"message\":\"" + safe + "\"}";
        }
    }

    private static String escapeJsonString(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }
}
