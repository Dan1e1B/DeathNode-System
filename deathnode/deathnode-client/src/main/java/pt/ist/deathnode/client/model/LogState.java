package pt.ist.deathnode.client.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

public class LogState {
    @JsonProperty("nodeId")
    @JsonAlias({"logId"})
    private Long nodeId;
    private long lastSeq;
    private String lastEntryHash;

    public LogState() { }

    public LogState(Long nodeId, long lastSeq, String lastEntryHash) {
        this.nodeId = nodeId;
        this.lastSeq = lastSeq;
        this.lastEntryHash = lastEntryHash;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public void setNodeId(Long nodeId) {
        this.nodeId = nodeId;
    }

    /** Backwards-compatible getter/setter for older code and older JSON. */
    public Long getLogId() {
        return nodeId;
    }

    public void setLogId(Long logId) {
        this.nodeId = logId;
    }

    public long getLastSeq() {
        return lastSeq;
    }

    public void setLastSeq(long lastSeq) {
        this.lastSeq = lastSeq;
    }

    public String getLastEntryHash() {
        return lastEntryHash;
    }

    public void setLastEntryHash(String lastEntryHash) {
        this.lastEntryHash = lastEntryHash;
    }
}
