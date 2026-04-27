package pt.ist.deathnode.proxy.abuse;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Persistent ban for a given {@code node_id}.
 *
 * <p>The proxy uses this as a local, durable deny-list.
 */
@Entity
@Table(name = "bans")
public class BanEntry {

	@Id
	@Column(name = "node_id", nullable = false)
	private Long nodeId;

	@Column(name = "banned_until", nullable = false)
	private Instant bannedUntil;

	@Column(name = "reason", nullable = false)
	private String reason;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected BanEntry() {
		// JPA
	}

	public BanEntry(Long nodeId, Instant bannedUntil, String reason, Instant createdAt) {
		this.nodeId = nodeId;
		this.bannedUntil = bannedUntil;
		this.reason = reason;
		this.createdAt = createdAt;
	}

	public Long getNodeId() {
		return nodeId;
	}

	public Instant getBannedUntil() {
		return bannedUntil;
	}

	public void setBannedUntil(Instant bannedUntil) {
		this.bannedUntil = bannedUntil;
	}

	public String getReason() {
		return reason;
	}

	public void setReason(String reason) {
		this.reason = reason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
