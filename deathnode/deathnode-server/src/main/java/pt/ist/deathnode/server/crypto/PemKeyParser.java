package pt.ist.deathnode.server.crypto;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Minimal PEM parser for EC public keys.
 */
public final class PemKeyParser {

	private PemKeyParser() {
	}

	public static PublicKey parseEcPublicKey(String pem) throws Exception {
		String normalized = pem
				.replace("-----BEGIN PUBLIC KEY-----", "")
				.replace("-----END PUBLIC KEY-----", "")
				.replaceAll("\\s+", "");
		byte[] der = Base64.getDecoder().decode(normalized);
		X509EncodedKeySpec spec = new X509EncodedKeySpec(der);
		return KeyFactory.getInstance("EC").generatePublic(spec);
	}
}
