package pt.ist.deathnode.client.config;

import java.nio.file.Path;
public class NodeConfig {
    private final Long nodeId;
    private final String apiBaseUrl;
    private final Path dataDir;
    private final Path keystore;
    private final Path tlsTrustStore;
    private final Path nodesTrustStore;
    private final String tlsPass;
    private final Path symKey;
    private final Path privKey;
    private final Path pubKey;

    public NodeConfig(Long nodeId, String apiBaseUrl, Path dataDir, Path keystore, Path tlsTrustStore, Path nodesTrustStore, String tlsPass, Path symKey, Path privKey, Path pubKey) {
        this.nodeId = nodeId;
        this.apiBaseUrl = apiBaseUrl;
        this.dataDir = dataDir;
        this.keystore = keystore;
        this.tlsTrustStore = tlsTrustStore;
        this.nodesTrustStore = nodesTrustStore;
        this.tlsPass = tlsPass;
        this.symKey =  symKey;
        this.privKey = privKey;
        this.pubKey = pubKey;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public Path getDataDir() {
        return dataDir;
    }

    public Path getKeystore() {
        return keystore;
    }

    public String getTlsPass() {
        return tlsPass;
    }

    /** TLS truststore (CA certs) for HTTPS/mTLS. */
    public Path getTlsTrustStore() {
        return tlsTrustStore;
    }

    /** Node signing public keys truststore (aliases like node-<id>) for envelope verification. */
    public Path getNodesTrustStore() {
        return nodesTrustStore;
    }

    /** Backwards-compatible alias (TLS truststore). */
    public Path getTrustStore() {
        return tlsTrustStore;
    }

    public Path getSymKey() {
        return symKey;
    }

    public Path getPrivKey() {
        return privKey;
    }

    public Path getPubKey() {
        return pubKey;
    }
}
