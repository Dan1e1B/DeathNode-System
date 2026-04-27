package pt.ist.deathnode.proxy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for proxy-side abuse control.
 *
 * <p>These settings are intended to be simple and explicit. They apply per {@code node_id}:
 *
 * <ul>
 *   <li>rate limit: max requests in a time window</li>
 *   <li>ban: persisted in H2 so it survives restarts</li>
 * </ul>
 */
@ConfigurationProperties(prefix = "proxy.abuse")
public class ProxyAbuseProperties {

	private final RateLimit rateLimit = new RateLimit();

	/** Ban duration in seconds when the rate limit is exceeded. */
	private long banSeconds = 300;

	public RateLimit getRateLimit() {
		return rateLimit;
	}

	public long getBanSeconds() {
		return banSeconds;
	}

	public void setBanSeconds(long banSeconds) {
		this.banSeconds = banSeconds;
	}

	public static class RateLimit {
		private boolean enabled = true;
		private int maxRequests = 60;
		private long windowSeconds = 60;

		public boolean isEnabled() {
			return enabled;
		}

		public void setEnabled(boolean enabled) {
			this.enabled = enabled;
		}

		public int getMaxRequests() {
			return maxRequests;
		}

		public void setMaxRequests(int maxRequests) {
			this.maxRequests = maxRequests;
		}

		public long getWindowSeconds() {
			return windowSeconds;
		}

		public void setWindowSeconds(long windowSeconds) {
			this.windowSeconds = windowSeconds;
		}
	}
}
