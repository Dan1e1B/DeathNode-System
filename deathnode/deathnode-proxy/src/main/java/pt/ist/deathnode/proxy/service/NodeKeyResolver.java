package pt.ist.deathnode.proxy.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.util.Base64;

/**
 * Resolves node signing public keys from a local truststore.
 *
 * <p>This avoids a proxy -> server dependency for signature verification.
 */
@Service
public class NodeKeyResolver {

    public record NodeInfo(long nodeId, String pubKeyFingerprint, PublicKey publicKey) {
    }

    private final KeyStore keyStore;
    private final char[] password;
    private final String aliasPrefix;

    public NodeKeyResolver(
            @Value("${proxy.node-keys.truststore.path}") Path truststorePath,
            @Value("${proxy.node-keys.truststore.password}") String truststorePassword,
            @Value("${proxy.node-keys.truststore.type:PKCS12}") String truststoreType,
            @Value("${proxy.node-keys.alias-prefix:node-}") String aliasPrefix
    ) {
        this.password = truststorePassword.toCharArray();
        this.aliasPrefix = aliasPrefix;

        try {
            KeyStore ks = KeyStore.getInstance(truststoreType);
            try (InputStream is = Files.newInputStream(truststorePath)) {
                ks.load(is, this.password);
            }
            this.keyStore = ks;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load proxy node truststore from: " + truststorePath, e);
        }
    }

    public NodeInfo fetchNodeInfo(long nodeId) throws Exception {
        String alias = aliasPrefix + nodeId;
        Certificate cert = keyStore.getCertificate(alias);
        if (cert == null) {
            throw new IllegalStateException("node public key not found in truststore (alias=" + alias + ")");
        }
        PublicKey publicKey = cert.getPublicKey();
        return new NodeInfo(nodeId, calculateFingerprint(publicKey), publicKey);
    }

    private static String calculateFingerprint(PublicKey publicKey) throws Exception {
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] digest = sha256.digest(publicKey.getEncoded());
        return Base64.getEncoder().encodeToString(digest);
    }
}
