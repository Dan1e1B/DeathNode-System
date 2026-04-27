package pt.ist.deathnode.server.service;

import org.springframework.stereotype.Service;
import pt.ist.deathnode.crypto.model.EncryptionBlock;
import pt.ist.deathnode.crypto.model.LogBlock;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.crypto.model.SignatureBlock;
import pt.ist.deathnode.server.model.SecureDocument;

import java.util.Base64;

/**
 * maps persisted {@link SecureDocument} rows back into {@link SecureEnvelope} objects.
 */
@Service
public class SecureEnvelopeMapper {

    public SecureEnvelope toEnvelope(SecureDocument doc) {
        EncryptionBlock enc = new EncryptionBlock();
        enc.setAlg(doc.getEncryptionAlg());
        enc.setIv(Base64.getEncoder().encodeToString(doc.getIv()));
        enc.setCiphertext(Base64.getEncoder().encodeToString(doc.getCiphertext()));
        enc.setTag(Base64.getEncoder().encodeToString(doc.getTag()));

        LogBlock log = new LogBlock();
        log.setNodeId(doc.getNodeId());
        log.setSeqNo(doc.getSeqNo());
        log.setPrevEntryHash(Base64.getEncoder().encodeToString(doc.getPrevEntryHash()));
        log.setEntryHash(Base64.getEncoder().encodeToString(doc.getEntryHash()));
        log.setHashAlg(doc.getHashAlg());

        SignatureBlock sig = new SignatureBlock();
        sig.setAlg(doc.getSigAlg());
        sig.setNodeId(doc.getSigNodeId());
        sig.setPubKeyFingerprint(Base64.getEncoder().encodeToString(doc.getPubkeyFingerprint()));
        sig.setSignature(Base64.getEncoder().encodeToString(doc.getSignature()));

        SecureEnvelope envelope = new SecureEnvelope();
        envelope.setFormatVersion(doc.getFormatVersion());
        envelope.setEncryption(enc);
        envelope.setLog(log);
        envelope.setSignature(sig);
        return envelope;
    }
}
