package pt.ist.deathnode.server.service;

import org.springframework.stereotype.Service;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.server.model.SecureDocument;

import java.time.Instant;
import java.util.Base64;

/**
 * maps an incoming {@link SecureEnvelope} to the persisted {@link SecureDocument} form.
 */
@Service
public class SecureDocumentMapper {
    /**
     * converts envelope fields (base64 strings) to stored byte[] fields.
     */
    public SecureDocument toEntity(SecureEnvelope env) {
        long nodeId = env.getLog().getNodeId();
        long sigNodeId = env.getSignature().getNodeId();
        if (nodeId != sigNodeId) {
            throw new IllegalArgumentException("node_id must match signature.node_id");
        }

        SecureDocument doc = new SecureDocument();
        doc.setFormatVersion(env.getFormatVersion());
        doc.setStoredAt(Instant.now());

        doc.setNodeId(nodeId);
        doc.setSeqNo(env.getLog().getSeqNo());
        doc.setPrevEntryHash(Base64.getDecoder().decode(env.getLog().getPrevEntryHash()));
        doc.setEntryHash(Base64.getDecoder().decode(env.getLog().getEntryHash()));
        doc.setHashAlg(env.getLog().getHashAlg());

        doc.setEncryptionAlg(env.getEncryption().getAlg());
        doc.setIv(Base64.getDecoder().decode(env.getEncryption().getIv()));
        doc.setCiphertext(Base64.getDecoder().decode(env.getEncryption().getCiphertext()));
        doc.setTag(Base64.getDecoder().decode(env.getEncryption().getTag()));

        doc.setSigAlg(env.getSignature().getAlg());
        doc.setSigNodeId(sigNodeId);
        doc.setSignature(Base64.getDecoder().decode(env.getSignature().getSignature()));
        doc.setPubkeyFingerprint(Base64.getDecoder().decode(env.getSignature().getPubKeyFingerprint()));

        return doc;
    }
}
