package pt.ist.deathnode.server.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pt.ist.deathnode.crypto.DeathNodeCrypto;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.server.model.Node;
import pt.ist.deathnode.server.model.SecureDocument;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Service
public class SecureEnvelopeVerificationService {

    private static final Logger log = LoggerFactory.getLogger(SecureEnvelopeVerificationService.class);

    private final DeathNodeCrypto crypto;
    private final NodeService nodeService;
    private final SecureDocumentService secureDocumentService;

    public SecureEnvelopeVerificationService(
            DeathNodeCrypto crypto,
            NodeService nodeService,
            SecureDocumentService secureDocumentService
    ) {
        this.crypto = crypto;
        this.nodeService = nodeService;
        this.secureDocumentService = secureDocumentService;
    }

     /**
      * verifies that an envelope is well-formed and is a valid next append for the node's chain.
      */
    public boolean verify(SecureEnvelope envelope) {

        try {
            if (!validateEnvelopeStructure(envelope)) return false;

            Node node = loadAndValidateNode(envelope);
            if (node == null) return false;

            if (!verifyCrypto(envelope, node)) return false;
            if (!validateSequenceNumber(envelope)) return false;
            if (!validatePreviousHash(envelope)) return false;

            return true;

        } catch (Exception e) {
            log.warn("Verification exception: nodeId={} seqNo={} err={}", safeNodeId(envelope), safeSeqNo(envelope), e.toString());
            return false;
        }
    }

    private boolean validateEnvelopeStructure(SecureEnvelope env) {

        if (env == null ||
            env.getLog() == null ||
            env.getEncryption() == null ||
            env.getSignature() == null) {
			log.info("Verify failed: missing required blocks (nodeId={} seqNo={})", safeNodeId(env), safeSeqNo(env));
            return false;
        }

        if (env.getFormatVersion() != 1) {
			log.info("Verify failed: unsupported format_version={} (nodeId={} seqNo={})",
				env.getFormatVersion(), safeNodeId(env), safeSeqNo(env));
            return false;
        }

        if (env.getLog().getNodeId() != env.getSignature().getNodeId()) {
			log.info("Verify failed: node_id mismatch (log.node_id={} sig.node_id={} seqNo={})",
				env.getLog().getNodeId(), env.getSignature().getNodeId(), safeSeqNo(env));
            return false;
        }

        return true;
    }


    private Node loadAndValidateNode(SecureEnvelope env) {

        long nodeId = env.getSignature().getNodeId();
        Node node = nodeService.get(nodeId).orElse(null);
        if (node == null) {
			log.info("Verify failed: unknown/unprovisioned nodeId={} (seqNo={})", nodeId, safeSeqNo(env));
			return null;
		}

        if (!node.getPubKeyFingerprint().equals(env.getSignature().getPubKeyFingerprint())) {
			log.info("Verify failed: pubkey fingerprint mismatch (nodeId={} seqNo={})", nodeId, safeSeqNo(env));
            return null;
        }

        return node;
    }

    private boolean verifyCrypto(SecureEnvelope env, Node node) {
        try {
            Map<Long, PublicKey> trustStore = new HashMap<>();
            trustStore.put(node.getNodeId(), parsePublicKey(node.getPublicKeyPem()));
            boolean ok = crypto.check(env, trustStore);
			if (!ok) {
				log.info("Verify failed: invalid signature/hash (nodeId={} seqNo={})", node.getNodeId(), safeSeqNo(env));
			}
			return ok;
        } catch (Exception e) {
			log.info("Verify failed: crypto exception (nodeId={} seqNo={} err={})", node.getNodeId(), safeSeqNo(env), e.toString());
            return false;
        }
    }


    private boolean validateSequenceNumber(SecureEnvelope env) {

        long nodeId = env.getSignature().getNodeId();
        SecureDocument last = secureDocumentService.findLastForNode(nodeId).orElse(null);

        long expectedSeq = (last == null) ? 0 : last.getSeqNo() + 1;
        long incomingSeq = env.getLog().getSeqNo();
        if (incomingSeq != expectedSeq) {
            log.info("Verify failed: seq_no mismatch (nodeId={} incomingSeq={} expectedSeq={})", nodeId, incomingSeq, expectedSeq);
            return false;
        }
        return true;
    }


    private boolean validatePreviousHash(SecureEnvelope env) {

        long nodeId = env.getSignature().getNodeId();
        SecureDocument last = secureDocumentService.findLastForNode(nodeId).orElse(null);

        byte[] incomingPrevHash = Base64.getDecoder().decode(env.getLog().getPrevEntryHash());

        if (last == null) {
            boolean ok = incomingPrevHash.length == 0;
            if (!ok) {
                log.info("Verify failed: expected empty prev_entry_hash for first entry (nodeId={} seqNo={})", nodeId, safeSeqNo(env));
            }
            return ok;
        }

        boolean ok = Arrays.equals(incomingPrevHash, last.getEntryHash());
        if (!ok) {
            String incomingB64 = env.getLog().getPrevEntryHash();
            String expectedB64 = Base64.getEncoder().encodeToString(last.getEntryHash());
            log.info(
                    "Verify failed: prev_entry_hash mismatch (nodeId={} incomingPrev={} expectedPrev={} seqNo={})",
                    nodeId,
                    truncate(incomingB64, 16),
                    truncate(expectedB64, 16),
                    safeSeqNo(env));
        }
        return ok;
    }

    private static Long safeNodeId(SecureEnvelope env) {
        if (env == null) return null;
        if (env.getLog() != null) return env.getLog().getNodeId();
        if (env.getSignature() != null) return env.getSignature().getNodeId();
        return null;
    }

    private static Long safeSeqNo(SecureEnvelope env) {
        if (env == null || env.getLog() == null) return null;
        return env.getLog().getSeqNo();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        if (s.length() <= max) return s;
        return s.substring(0, max) + "…";
    }

    private PublicKey parsePublicKey(String pem) throws Exception {
        String normalized = pem
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(normalized);
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
    }
}
