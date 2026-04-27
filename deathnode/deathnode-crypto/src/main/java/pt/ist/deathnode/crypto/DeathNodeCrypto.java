package pt.ist.deathnode.crypto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import pt.ist.deathnode.crypto.model.*;
import pt.ist.deathnode.crypto.utils.CryptoUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Map;
import java.util.TreeMap;

/**
 * core class for handling the secure document format.
 * handles protection (encryption + signing), checking (verification), and unprotection (decryption).
 */
public class DeathNodeCrypto {

    private final ObjectMapper objectMapper;

    /**
     * initializes the crypto module.
     */
    public DeathNodeCrypto() {
        this.objectMapper = new ObjectMapper();
        // ensure deterministic output for signing
        this.objectMapper.configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    /**
     * protects a report by encrypting it and signing the metadata.
     *
     * @param plaintextReport the report object to protect
     * @param nodeId the id of the node creating the log
     * @param seqNo the sequence number of the log
     * @param prevEntryHash the hash of the previous entry in the chain
     * @param groupKey the symmetric key for encryption
     * @param nodePrivateKey the private key for signing
     * @return the secure envelope containing the protected report
     * @throws Exception if anything goes wrong
     */
    public SecureEnvelope protect(Object plaintextReport, long nodeId, long seqNo, String prevEntryHash, SecretKey groupKey, PrivateKey nodePrivateKey) throws Exception {
        return protect(plaintextReport, nodeId, seqNo, prevEntryHash, groupKey, nodePrivateKey, null);
    }

    /**
     * protects a report by encrypting it and signing the metadata.
     * includes the public key fingerprint if the public key is provided.
     *
     * @param plaintextReport the report object to protect
    * @param nodeId the id of the node creating the log
     * @param seqNo the sequence number of the log
     * @param prevEntryHash the hash of the previous entry in the chain
     * @param groupKey the symmetric key for encryption
     * @param nodePrivateKey the private key for signing
     * @param nodePublicKey the public key to calculate fingerprint (optional)
     * @return the secure envelope containing the protected report
     * @throws Exception if anything goes wrong
     */
    public SecureEnvelope protect(Object plaintextReport, long nodeId, long seqNo, String prevEntryHash, SecretKey groupKey, PrivateKey nodePrivateKey, PublicKey nodePublicKey) throws Exception {
        // serialize plaintext
        byte[] plaintextBytes = objectMapper.writeValueAsBytes(plaintextReport);

        // encrypt
        byte[] iv = CryptoUtils.generateIv();
        byte[] ciphertextWithTag = CryptoUtils.encryptAesGcm(plaintextBytes, groupKey, iv);
        
        // java's gcm implementation appends the tag to the ciphertext.
        // we need to split them if we want to store them separately as per the design.
        // tag length is 128 bits (16 bytes).
        int tagLength = 16;
        int cipherLength = ciphertextWithTag.length - tagLength;
        byte[] cipherBytes = new byte[cipherLength];
        byte[] tagBytes = new byte[tagLength];
        System.arraycopy(ciphertextWithTag, 0, cipherBytes, 0, cipherLength);
        System.arraycopy(ciphertextWithTag, cipherLength, tagBytes, 0, tagLength);

        EncryptionBlock encBlock = new EncryptionBlock();
        encBlock.setIv(CryptoUtils.base64Encode(iv));
        encBlock.setCiphertext(CryptoUtils.base64Encode(cipherBytes));
        encBlock.setTag(CryptoUtils.base64Encode(tagBytes));

        // create log block
        LogBlock logBlock = new LogBlock();
        logBlock.setNodeId(nodeId);
        logBlock.setSeqNo(seqNo);
        logBlock.setPrevEntryHash(prevEntryHash);
        
        // calculate entry hash
        // entry_hash = sha256(node_id || seq_no || prev_entry_hash || iv || ciphertext)
        String entryHashInput = nodeId + seqNo + prevEntryHash + encBlock.getIv() + encBlock.getCiphertext();
        byte[] entryHash = CryptoUtils.sha256(entryHashInput.getBytes(StandardCharsets.UTF_8));
        logBlock.setEntryHash(CryptoUtils.base64Encode(entryHash));

        // sign
        // canonicalize { "log": ..., "encryption": ... }
        // we use treemap to ensure order, although objectmapper is configured to sort keys too.
        Map<String, Object> toSign = new TreeMap<>();
        toSign.put("log", logBlock);
        toSign.put("encryption", encBlock);
        
        byte[] bytesToSign = objectMapper.writeValueAsBytes(toSign);
        
        byte[] signatureBytes = CryptoUtils.sign(bytesToSign, nodePrivateKey);

        SignatureBlock sigBlock = new SignatureBlock();
        sigBlock.setNodeId(nodeId);
        if (nodePublicKey != null) {
            sigBlock.setPubKeyFingerprint(CryptoUtils.calculateFingerprint(nodePublicKey));
        }
        sigBlock.setSignature(CryptoUtils.base64Encode(signatureBytes));

        SecureEnvelope envelope = new SecureEnvelope();
        envelope.setEncryption(encBlock);
        envelope.setLog(logBlock);
        envelope.setSignature(sigBlock);

        return envelope;
    }

    /**
     * checks the validity of a secure envelope.
     * verifies the entry hash and the signature.
     *
     * @param envelope the secure envelope to check
     * @param trustStore a map of node ids to public keys
     * @return true if valid, false otherwise
     * @throws Exception if anything goes wrong
     */
    public boolean check(SecureEnvelope envelope, Map<Long, PublicKey> trustStore) throws Exception {
        // recompute entry hash
        LogBlock log = envelope.getLog();
        EncryptionBlock enc = envelope.getEncryption();
        
        String entryHashInput = log.getNodeId() + log.getSeqNo() + log.getPrevEntryHash() + enc.getIv() + enc.getCiphertext();
        byte[] calculatedHash = CryptoUtils.sha256(entryHashInput.getBytes(StandardCharsets.UTF_8));
        String calculatedHashB64 = CryptoUtils.base64Encode(calculatedHash);
        
        if (!calculatedHashB64.equals(log.getEntryHash())) {
            System.err.println("hash mismatch! calculated: " + calculatedHashB64 + ", expected: " + log.getEntryHash());
            return false;
        }

        // verify signature
        SignatureBlock sig = envelope.getSignature();
        PublicKey pubKey = trustStore.get(sig.getNodeId());
        if (pubKey == null) {
            System.err.println("public key not found for node: " + sig.getNodeId());
            return false;
        }
        
        // verify fingerprint if present
        if (sig.getPubKeyFingerprint() != null) {
            String calculatedFingerprint = CryptoUtils.calculateFingerprint(pubKey);
            if (!calculatedFingerprint.equals(sig.getPubKeyFingerprint())) {
                System.err.println("fingerprint mismatch!");
                return false;
            }
        }

        Map<String, Object> signedData = new TreeMap<>();
        signedData.put("log", log);
        signedData.put("encryption", enc);
        
        byte[] bytesToVerify = objectMapper.writeValueAsBytes(signedData);
        byte[] signatureBytes = CryptoUtils.base64Decode(sig.getSignature());
        
        return CryptoUtils.verifySignature(bytesToVerify, signatureBytes, pubKey);
    }

    /**
     * unprotects (decrypts) a secure envelope.
     *
     * @param envelope the secure envelope to unprotect
     * @param groupKey the symmetric key for decryption
     * @return the decrypted report as a json node
     * @throws Exception if anything goes wrong
     */
    public JsonNode unprotect(SecureEnvelope envelope, SecretKey groupKey) throws Exception {
        EncryptionBlock enc = envelope.getEncryption();
        byte[] iv = CryptoUtils.base64Decode(enc.getIv());
        byte[] ciphertext = CryptoUtils.base64Decode(enc.getCiphertext());
        byte[] tag = CryptoUtils.base64Decode(enc.getTag());
        
        // reassemble ciphertext + tag for java gcm
        byte[] ciphertextWithTag = new byte[ciphertext.length + tag.length];
        System.arraycopy(ciphertext, 0, ciphertextWithTag, 0, ciphertext.length);
        System.arraycopy(tag, 0, ciphertextWithTag, ciphertext.length, tag.length);
        
        byte[] decryptedBytes = CryptoUtils.decryptAesGcm(ciphertextWithTag, groupKey, iv);
        return objectMapper.readTree(decryptedBytes);
    }
}
