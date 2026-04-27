package pt.ist.deathnode.proxy.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
 * Proxies the server node directory endpoint so clients only talk to the proxy.
 */
@RestController
@RequestMapping("/directory")
public class NodeDirectoryProxyController {

    private static final Logger log = LoggerFactory.getLogger(NodeDirectoryProxyController.class);

    private final HttpClient httpClient;
    private final String upstreamBaseUrl;

    public NodeDirectoryProxyController(
            UpstreamHttpClientProvider upstreamHttpClientProvider,
            @Value("${proxy.upstream.base-url}") String upstreamBaseUrl
    ) {
        this.httpClient = upstreamHttpClientProvider.get();
        this.upstreamBaseUrl = upstreamBaseUrl;
    }

    @GetMapping("/nodes")
    public ResponseEntity<String> listNodes() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamBaseUrl + "/directory/nodes"))
                    .timeout(Duration.ofSeconds(8))
                    .header("Accept", MediaType.APPLICATION_JSON_VALUE)
                    .GET()
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            log.info("/directory/nodes upstream status={}", resp.statusCode());
            return ResponseEntity.status(resp.statusCode()).contentType(MediaType.APPLICATION_JSON).body(resp.body());
        } catch (Exception e) {
            log.warn("/directory/nodes upstream error: {}", e.toString());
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
