package pt.ist.deathnode.server.controller.dto;

/**
 * Minimal "head" state for a node's chain as stored on the server.
 *
 * <p>{@code lastSeq} is the highest stored sequence for the node, or -1 if the server has no entries.
 * {@code lastEntryHash} is the base64-encoded entry_hash for {@code lastSeq}, or "" if none.
 * {@code nextSeq} is the next expected seq_no for an upload.
 */
public record SyncHeadResponse(long nodeId, long lastSeq, String lastEntryHash, long nextSeq) {
    public static SyncHeadResponse empty(long nodeId) {
        return new SyncHeadResponse(nodeId, -1L, "", 0L);
    }
}
