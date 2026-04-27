package pt.ist.deathnode.client.http;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import pt.ist.deathnode.crypto.model.SecureEnvelope;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;

public class ServerClient {

    private final String baseUrl;
    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Duration requestTimeout;
    private final Duration connectTimeout;

    private static int readEnvInt(String name, int defaultValue) {
        String raw = System.getenv(name);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private static Duration secondsEnv(String name, int defaultSeconds) {
        int v = readEnvInt(name, defaultSeconds);
        if (v <= 0) {
            v = defaultSeconds;
        }
        return Duration.ofSeconds(v);
    }

    public ServerClient(String baseUrl) {
        this.baseUrl = baseUrl;
        this.requestTimeout = secondsEnv("DEATHNODE_HTTP_TIMEOUT_SECONDS", 15);
        this.connectTimeout = secondsEnv("DEATHNODE_HTTP_CONNECT_TIMEOUT_SECONDS", 5);
        this.http = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
    }

    public ServerClient(String baseUrl, Path clientKeystore, Path clientTruststore, String password) {
        this.baseUrl = baseUrl;
        try {
            char[] pass = password.toCharArray();

            this.requestTimeout = secondsEnv("DEATHNODE_HTTP_TIMEOUT_SECONDS", 15);
            this.connectTimeout = secondsEnv("DEATHNODE_HTTP_CONNECT_TIMEOUT_SECONDS", 5);

            // Load client key (for mutual TLS) and CA (to trust proxy/server)
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream is = Files.newInputStream(clientKeystore)) {
                ks.load(is, pass);
            }

            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, pass);

            KeyStore ts = KeyStore.getInstance("PKCS12");
            try (InputStream is = Files.newInputStream(clientTruststore)) {
                ts.load(is, pass);
            }

            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ts);

            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(kmf.getKeyManagers(), tmf.getTrustManagers(), new SecureRandom());

            this.http = HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .connectTimeout(connectTimeout)
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("Failed to init TLS for ServerClient", e);
        }
    }

    private HttpRequest.Builder newRequest(String path) {
        return HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(requestTimeout);
    }

    private HttpResponse<String> send(HttpRequest req, String opName) throws Exception {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (java.net.http.HttpTimeoutException e) {
            throw new RuntimeException(opName + " timed out after " + requestTimeout.getSeconds() + "s (url=" + req.uri() + ")", e);
        } catch (Exception e) {
            throw new RuntimeException(opName + " failed (url=" + req.uri() + "): " + e.getMessage(), e);
        }
    }

    public void uploadReport(SecureEnvelope env) throws Exception {
        String json = mapper.writeValueAsString(env);
        HttpRequest req = newRequest("/sync")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> resp = send(req, "Upload");
        if (resp.statusCode() >= 300) {
            throw new RuntimeException("Upload failed: " + resp.statusCode() + " " + resp.body());
        }
    }

    /**
     * Ask the server what it currently has for a node chain.
     * GET /sync/{nodeId}/head
     */
    public SyncHeadResponse head(Long nodeId) throws Exception {
        HttpRequest req = newRequest("/sync/" + nodeId + "/head")
                .GET()
                .build();

        HttpResponse<String> resp = send(req, "Head");
        if (resp.statusCode() != 200) {
            throw new RuntimeException("Head failed: " + resp.statusCode() + " " + resp.body());
        }
        return mapper.readValue(resp.body(), SyncHeadResponse.class);
    }

    /**
     * Discover all known nodeIds from the system (via the proxy).
     * GET /directory/nodes
     */
    public List<Long> listNodeIds() throws Exception {
        HttpRequest req = newRequest("/directory/nodes")
                .GET()
                .build();

        HttpResponse<String> resp = send(req, "List nodes");
        if (resp.statusCode() != 200) {
            throw new RuntimeException("List nodes failed: " + resp.statusCode() + " " + resp.body());
        }

        NodeIdListResponse response = mapper.readValue(resp.body(), NodeIdListResponse.class);
        return response.nodeIds();
    }

    /**
     * Fetch envelopes for a node after a given sequence number.
     * GET /sync/{nodeId}?afterSeq={seqNo}&limit={limit}
     * 
     * @param nodeId the node identifier (can be this node or another node)
     * @param afterSeq fetch envelopes with seq_no > afterSeq
     * @return list of secure envelopes
     */
    public List<SecureEnvelope> fetchSince(Long nodeId, long afterSeq) throws Exception {

        String url = String.format("%s/sync/%d?afterSeq=%d&limit=%d",
                baseUrl, nodeId, afterSeq, 500);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(requestTimeout)
                .GET()
                .build();
        
        HttpResponse<String> resp = send(req, "Fetch");
        if (resp.statusCode() != 200) {
            throw new RuntimeException("Fetch failed: " + resp.statusCode() + " " + resp.body());
        }
        
        // Server canonical response shape: {nodeId, afterSeq, nextAfterSeq, items}
        SyncPullResponse response = mapper.readValue(resp.body(), SyncPullResponse.class);
        return response.items();
    }

    /**
     * DTO matching server's SyncPullResponse
     */
    private record SyncPullResponse(
        long nodeId,
        long afterSeq,
        long nextAfterSeq,
        List<SecureEnvelope> items
    ) {}

    private record NodeIdListResponse(
        List<Long> nodeIds
    ) {}

    public record SyncHeadResponse(
            long nodeId,
            long lastSeq,
            String lastEntryHash,
            long nextSeq
    ) {}
}