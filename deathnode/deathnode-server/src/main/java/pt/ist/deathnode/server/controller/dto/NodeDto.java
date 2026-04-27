package pt.ist.deathnode.server.controller.dto;

/**
 * dto for node registration and lookup.
 *
 * <p>the server stores the node public key (pem) and its fingerprint so it can
 * verify submitted envelopes.
 */
public record NodeDto(long nodeId, String pubKeyFingerprint, String publicKeyPem) {
}
