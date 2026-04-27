package pt.ist.deathnode.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pt.ist.deathnode.crypto.DeathNodeCrypto;

/**
 * Spring wiring for the (non-Spring) crypto library.
 */
@Configuration
public class CryptoBeansConfig {

	@Bean
	public DeathNodeCrypto deathNodeCrypto() {
		return new DeathNodeCrypto();
	}
}
