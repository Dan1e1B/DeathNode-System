package pt.ist.deathnode.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Represents a DeathNode participant. Stores the public key and its fingerprint
 * so the server can verify envelopes produced by this node.
 */
@Entity
@Table(name = "nodes")
public class Node {

    @Id
    @Column(name = "node_id", nullable = false, updatable = false)
    private Long nodeId;

    @Column(name = "pubkey_fingerprint", nullable = false, length = 200)
    private String pubKeyFingerprint; // base64(SHA-256(pubkey DER))

    @Column(name = "public_key_pem", nullable = false, columnDefinition = "TEXT")
    private String publicKeyPem; // PEM string of the public key

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Node() {
    }

    public Node(Long nodeId, String pubKeyFingerprint, String publicKeyPem) {
        this.nodeId = nodeId;
        this.pubKeyFingerprint = pubKeyFingerprint;
        this.publicKeyPem = publicKeyPem;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public void setNodeId(Long nodeId) {
        this.nodeId = nodeId;
    }

    public String getPubKeyFingerprint() {
        return pubKeyFingerprint;
    }

    public void setPubKeyFingerprint(String pubKeyFingerprint) {
        this.pubKeyFingerprint = pubKeyFingerprint;
    }

    public String getPublicKeyPem() {
        return publicKeyPem;
    }

    public void setPublicKeyPem(String publicKeyPem) {
        this.publicKeyPem = publicKeyPem;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
