package pt.ist.deathnode.proxy.abuse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import pt.ist.deathnode.proxy.config.ProxyAbuseProperties;

/**
 * Simple in-memory rate limiter keyed by {@code node_id}.
 *
 * <p>This is intentionally not persisted: the durable control is the ban list.
 */
@Service
public class RateLimiterService {

	private final ProxyAbuseProperties properties;
	private final Clock clock;
	private final Map<Long, WindowCounter> counters = new ConcurrentHashMap<>();

	@Autowired
	public RateLimiterService(ProxyAbuseProperties properties) {
		this(properties, Clock.systemUTC());
	}

	RateLimiterService(ProxyAbuseProperties properties, Clock clock) {
		this.properties = properties;
		this.clock = clock;
	}

	public boolean isEnabled() {
		return properties.getRateLimit().isEnabled();
	}

	/**
	 * Records a request for a node.
	 *
	 * @return true if the request is allowed, false if it exceeds the configured limit.
	 */
	public boolean allowRequest(Long nodeId) {
		if (!isEnabled()) {
			return true;
		}

		long windowSeconds = properties.getRateLimit().getWindowSeconds();
		int maxRequests = properties.getRateLimit().getMaxRequests();
		Instant now = Instant.now(clock);

		WindowCounter counter = counters.computeIfAbsent(nodeId,
				ignored -> new WindowCounter(now, Duration.ofSeconds(windowSeconds)));

		synchronized (counter) {
			counter.rotateIfNeeded(now);
			counter.count++;
			return counter.count <= maxRequests;
		}
	}

	private static final class WindowCounter {
		private final Duration window;
		private Instant windowStart;
		private int count;

		private WindowCounter(Instant now, Duration window) {
			this.window = window;
			this.windowStart = now;
			this.count = 0;
		}

		private void rotateIfNeeded(Instant now) {
			if (!now.isBefore(windowStart.plus(window))) {
				this.windowStart = now;
				this.count = 0;
			}
		}
	}
}
