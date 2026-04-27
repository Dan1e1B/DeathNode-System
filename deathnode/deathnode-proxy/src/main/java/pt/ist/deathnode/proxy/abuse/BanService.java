package pt.ist.deathnode.proxy.abuse;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stores and evaluates node bans.
 */
@Service
public class BanService {

	private static final Logger log = LoggerFactory.getLogger(BanService.class);

	private final BanEntryRepository banEntryRepository;
	private final Clock clock;

	@Autowired
	public BanService(BanEntryRepository banEntryRepository) {
		this(banEntryRepository, Clock.systemUTC());
	}

	BanService(BanEntryRepository banEntryRepository, Clock clock) {
		this.banEntryRepository = banEntryRepository;
		this.clock = clock;
	}

	/**
	 * Returns the active ban if the node is currently banned.
	 */
	@Transactional(readOnly = true)
	public Optional<BanEntry> getActiveBan(Long nodeId) {
		Optional<BanEntry> entry = banEntryRepository.findById(nodeId);
		if (entry.isEmpty()) {
			return Optional.empty();
		}
		Instant now = Instant.now(clock);
		if (entry.get().getBannedUntil().isAfter(now)) {
			return entry;
		}
		return Optional.empty();
	}

	@Transactional
	public BanEntry banUntil(Long nodeId, Instant bannedUntil, String reason) {
		Instant now = Instant.now(clock);
		BanEntry entry = banEntryRepository.findById(nodeId)
				.orElseGet(() -> new BanEntry(nodeId, bannedUntil, reason, now));
		entry.setBannedUntil(bannedUntil);
		entry.setReason(reason);
		log.info("Ban applied: nodeId={} bannedUntil={} reason={}", nodeId, bannedUntil, reason);
		return banEntryRepository.save(entry);
	}

	@Transactional
	public void unban(Long nodeId) {
		log.info("Unbanned: nodeId={}", nodeId);
		banEntryRepository.deleteById(nodeId);
	}
}
