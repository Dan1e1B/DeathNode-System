package pt.ist.deathnode.proxy.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ist.deathnode.proxy.service.UpstreamHttpClientProvider;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Test-only endpoint to validate proxy passthrough to the upstream server.
 *
 * <p>Disabled by default. Enable with {@code deathnode.test.enabled=true}.
 */
@RestController
@RequestMapping("/__test")
@ConditionalOnProperty(name = "deathnode.test.enabled", havingValue = "true")
public class TestProxyController {

	private final HttpClient httpClient;
	private final String upstreamBaseUrl;

	public TestProxyController(UpstreamHttpClientProvider upstreamHttpClientProvider,
							 @Value("${proxy.upstream.base-url}") String upstreamBaseUrl) {
		this.httpClient = upstreamHttpClientProvider.get();
		this.upstreamBaseUrl = upstreamBaseUrl;
	}

	@GetMapping(value = "/passthrough", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<String> passthrough() {
		try {
			HttpRequest req = HttpRequest.newBuilder()
					.uri(URI.create(upstreamBaseUrl + "/__test/ping"))
					.timeout(Duration.ofSeconds(5))
					.header("Accept", "application/json")
					.GET()
					.build();

			HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

			return ResponseEntity.status(resp.statusCode())
					.header("X-DeathNode-Proxy", "passthrough")
					.contentType(MediaType.APPLICATION_JSON)
					.body(resp.body());
		} catch (Exception e) {
			return ResponseEntity.status(502)
					.contentType(MediaType.APPLICATION_JSON)
					.body("{\"status\":\"UPSTREAM_ERROR\",\"message\":\"" + escapeJsonString(e.getMessage()) + "\"}");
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
