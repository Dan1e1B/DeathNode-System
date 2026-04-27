package pt.ist.deathnode.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * Persisted form of a SecureEnvelope. Stores binary fields as byte arrays and
 * keeps the chain position to enforce per-node ordering.
 */
@Entity
@Table(
    name = "secure_documents",
    uniqueConstraints = @UniqueConstraint(columnNames = {"node_id", "seq_no"})
)
public class SecureDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "format_version", nullable = false)
    private int formatVersion;

    @Column(name = "stored_at", nullable = false)
    private Instant storedAt = Instant.now();

    // Chain block
    @Column(name = "node_id", nullable = false)
    private Long nodeId;

    @Column(name = "seq_no", nullable = false)
    private long seqNo;

    @Column(name = "prev_entry_hash", nullable = false)
    private byte[] prevEntryHash;

    @Column(name = "entry_hash", nullable = false)
    private byte[] entryHash;

    @Column(name = "hash_alg", nullable = false, length = 50)
    private String hashAlg;

    // Encryption block
    @Column(name = "encryption_alg", nullable = false, length = 50)
    private String encryptionAlg;

    @Column(name = "iv", nullable = false)
    private byte[] iv;

    @Lob
    @Column(name = "ciphertext", nullable = false)
    private byte[] ciphertext;

    @Column(name = "tag", nullable = false)
    private byte[] tag;

    // Signature block
    @Column(name = "sig_alg", nullable = false, length = 50)
    private String sigAlg;

    @Column(name = "sig_node_id", nullable = false)
    private Long sigNodeId;

    @Column(name = "signature", nullable = false)
    private byte[] signature;

    @Column(name = "pubkey_fingerprint", nullable = false)
    private byte[] pubkeyFingerprint;

    public SecureDocument() {
    }

    public Long getId() {
        return id;
    }

    public int getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(int formatVersion) {
        this.formatVersion = formatVersion;
    }

    public Instant getStoredAt() {
        return storedAt;
    }

    public void setStoredAt(Instant storedAt) {
        this.storedAt = storedAt;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public void setNodeId(Long nodeId) {
        this.nodeId = nodeId;
    }

    public long getSeqNo() {
        return seqNo;
    }

    public void setSeqNo(long seqNo) {
        this.seqNo = seqNo;
    }

    public byte[] getPrevEntryHash() {
        return prevEntryHash;
    }

    public void setPrevEntryHash(byte[] prevEntryHash) {
        this.prevEntryHash = prevEntryHash;
    }

    public byte[] getEntryHash() {
        return entryHash;
    }

    public void setEntryHash(byte[] entryHash) {
        this.entryHash = entryHash;
    }

    public String getHashAlg() {
        return hashAlg;
    }

    public void setHashAlg(String hashAlg) {
        this.hashAlg = hashAlg;
    }

    public String getEncryptionAlg() {
        return encryptionAlg;
    }

    public void setEncryptionAlg(String encryptionAlg) {
        this.encryptionAlg = encryptionAlg;
    }

    public byte[] getIv() {
        return iv;
    }

    public void setIv(byte[] iv) {
        this.iv = iv;
    }

    public byte[] getCiphertext() {
        return ciphertext;
    }

    public void setCiphertext(byte[] ciphertext) {
        this.ciphertext = ciphertext;
    }

    public byte[] getTag() {
        return tag;
    }

    public void setTag(byte[] tag) {
        this.tag = tag;
    }

    public String getSigAlg() {
        return sigAlg;
    }

    public void setSigAlg(String sigAlg) {
        this.sigAlg = sigAlg;
    }

    public Long getSigNodeId() {
        return sigNodeId;
    }

    public void setSigNodeId(Long sigNodeId) {
        this.sigNodeId = sigNodeId;
    }

    public byte[] getSignature() {
        return signature;
    }

    public void setSignature(byte[] signature) {
        this.signature = signature;
    }

    public byte[] getPubkeyFingerprint() {
        return pubkeyFingerprint;
    }

    public void setPubkeyFingerprint(byte[] pubkeyFingerprint) {
        this.pubkeyFingerprint = pubkeyFingerprint;
    }
}
