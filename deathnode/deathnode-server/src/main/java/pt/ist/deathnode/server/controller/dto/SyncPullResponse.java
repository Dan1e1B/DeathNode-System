package pt.ist.deathnode.server.controller.dto;

import pt.ist.deathnode.crypto.model.SecureEnvelope;

import java.util.List;

/**
 * response for pulling a node's chain history.
 *
 * <p>{@code afterSeq} is the caller's last seen sequence. {@code items} contains
 * all entries with {@code seq_no > afterSeq} up to {@code limit}.
 *
 * <p>{@code nextAfterSeq} is the sequence number the caller should use as the
 * next {@code afterSeq} when polling again (equal to the last returned item's
 * {@code seq_no}, or the input {@code afterSeq} if no items were returned).
 */
public record SyncPullResponse(long nodeId, long afterSeq, long nextAfterSeq, List<SecureEnvelope> items) {
    public static SyncPullResponse of(long nodeId, long afterSeq, List<SecureEnvelope> items) {
        long next = afterSeq;
        if (items != null && !items.isEmpty()) {
            next = items.get(items.size() - 1).getLog().getSeqNo();
        }
        return new SyncPullResponse(nodeId, afterSeq, next, items);
    }
}
