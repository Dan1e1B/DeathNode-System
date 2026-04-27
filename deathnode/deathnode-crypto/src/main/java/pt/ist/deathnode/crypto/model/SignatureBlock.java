package pt.ist.deathnode.crypto.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * represents the signature block in the secure envelope.
 * contains the signature and signer information.
 */
public class SignatureBlock {
    @JsonProperty("alg")
    private String alg = "ECDSA-SHA256";

    @JsonProperty("node_id")
    private long nodeId;

    @JsonProperty("pubkey_fingerprint")
    private String pubKeyFingerprint;

    @JsonProperty("signature")
    private String signature;

    public String getAlg() { return alg; }
    public void setAlg(String alg) { this.alg = alg; }

    public long getNodeId() { return nodeId; }
    public void setNodeId(long nodeId) { this.nodeId = nodeId; }

    public String getPubKeyFingerprint() { return pubKeyFingerprint; }
    public void setPubKeyFingerprint(String pubKeyFingerprint) { this.pubKeyFingerprint = pubKeyFingerprint; }

    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
}
