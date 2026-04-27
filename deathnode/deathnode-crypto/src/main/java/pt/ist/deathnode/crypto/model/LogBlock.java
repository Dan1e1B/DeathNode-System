package pt.ist.deathnode.crypto.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * represents the log block in the secure envelope.
 * contains metadata about the log entry and the hash chain.
 */
public class LogBlock {
    @JsonProperty("node_id")
    private long nodeId;

    @JsonProperty("seq_no")
    private long seqNo;

    @JsonProperty("prev_entry_hash")
    private String prevEntryHash;

    @JsonProperty("entry_hash")
    private String entryHash;

    @JsonProperty("hash_alg")
    private String hashAlg = "SHA-256";

    public long getNodeId() { return nodeId; }
    public void setNodeId(long nodeId) { this.nodeId = nodeId; }

    public long getSeqNo() { return seqNo; }
    public void setSeqNo(long seqNo) { this.seqNo = seqNo; }

    public String getPrevEntryHash() { return prevEntryHash; }
    public void setPrevEntryHash(String prevEntryHash) { this.prevEntryHash = prevEntryHash; }

    public String getEntryHash() { return entryHash; }
    public void setEntryHash(String entryHash) { this.entryHash = entryHash; }

    public String getHashAlg() { return hashAlg; }
    public void setHashAlg(String hashAlg) { this.hashAlg = hashAlg; }
}
