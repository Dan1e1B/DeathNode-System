package pt.ist.deathnode.server.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small test-only endpoints meant for local debugging.
 *
 * <p>Disabled by default. Enable with:
 * <ul>
 *   <li>{@code deathnode.test.enabled=true}</li>
 * </ul>
 */
@RestController
@RequestMapping("/__test")
@ConditionalOnProperty(name = "deathnode.test.enabled", havingValue = "true")
public class TestController {

	@GetMapping(value = "/ping", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, Object>> ping() {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("service", "deathnode-server");
		payload.put("status", "ok");
		payload.put("time", Instant.now().toString());
		return ResponseEntity.ok(payload);
	}
}
