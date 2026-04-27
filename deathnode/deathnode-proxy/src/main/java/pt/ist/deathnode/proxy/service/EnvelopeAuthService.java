package pt.ist.deathnode.proxy.service;

import org.springframework.stereotype.Service;
import pt.ist.deathnode.crypto.DeathNodeCrypto;
import pt.ist.deathnode.crypto.model.SecureEnvelope;

import java.security.PublicKey;
import java.util.HashMap;
import java.util.Map;

@Service
public class EnvelopeAuthService {

    private final DeathNodeCrypto crypto;
    private final NodeKeyResolver nodeKeyResolver;

    public EnvelopeAuthService(DeathNodeCrypto crypto, NodeKeyResolver nodeKeyResolver) {
        this.crypto = crypto;
        this.nodeKeyResolver = nodeKeyResolver;
    }

    public void verify(SecureEnvelope env) throws Exception {
        if (env == null || env.getLog() == null || env.getSignature() == null || env.getEncryption() == null) {
            throw new IllegalArgumentException("missing required blocks");
        }
        if (env.getLog().getNodeId() != env.getSignature().getNodeId()) {
            throw new IllegalArgumentException("node_id must match signature.node_id");
        }

        long nodeId = env.getSignature().getNodeId();

        NodeKeyResolver.NodeInfo node = nodeKeyResolver.fetchNodeInfo(nodeId);
        if (node.pubKeyFingerprint() == null || !node.pubKeyFingerprint().equals(env.getSignature().getPubKeyFingerprint())) {
            throw new IllegalArgumentException("pubkey fingerprint mismatch");
        }

        PublicKey pubKey = node.publicKey();
        Map<Long, PublicKey> trustStore = new HashMap<>();
        trustStore.put(nodeId, pubKey);

        if (!crypto.check(env, trustStore)) {
            throw new IllegalArgumentException("invalid envelope signature/hash");
        }
    }
}
