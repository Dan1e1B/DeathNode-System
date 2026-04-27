package pt.ist.deathnode.crypto.utils;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.*;
import java.util.Base64;

/**
 * utility class for cryptographic operations.
 * provides wrappers for aes-gcm, sha-256, and ecdsa.
 */
public class CryptoUtils {

    private static final String AES_GCM_NO_PADDING = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128;
    private static final int GCM_IV_LENGTH = 12;
    private static final String HASH_ALGO = "SHA-256";
    private static final String SIGNATURE_ALGO = "SHA256withECDSA";

    /**
     * encrypts data using aes-gcm.
     *
     * @param plaintext the data to encrypt
     * @param key the symmetric key
     * @param iv the initialization vector
     * @return the ciphertext (including tag)
     * @throws GeneralSecurityException if encryption fails
     */
    public static byte[] encryptAesGcm(byte[] plaintext, SecretKey key, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.ENCRYPT_MODE, key, spec);
        return cipher.doFinal(plaintext);
    }

    /**
     * decrypts data using aes-gcm.
     *
     * @param ciphertext the ciphertext to decrypt (including tag)
     * @param key the symmetric key
     * @param iv the initialization vector
     * @return the plaintext
     * @throws GeneralSecurityException if decryption fails
     */
    public static byte[] decryptAesGcm(byte[] ciphertext, SecretKey key, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);
        return cipher.doFinal(ciphertext);
    }

    /**
     * generates a random initialization vector.
     *
     * @return the generated iv
     */
    public static byte[] generateIv() {
        byte[] iv = new byte[GCM_IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        return iv;
    }

    /**
     * calculates the sha-256 hash of the input.
     *
     * @param input the data to hash
     * @return the hash
     * @throws NoSuchAlgorithmException if sha-256 is not available
     */
    public static byte[] sha256(byte[] input) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance(HASH_ALGO);
        return digest.digest(input);
    }

    /**
     * signs data using ecdsa.
     *
     * @param data the data to sign
     * @param privateKey the private key
     * @return the signature
     * @throws GeneralSecurityException if signing fails
     */
    public static byte[] sign(byte[] data, PrivateKey privateKey) throws GeneralSecurityException {
        Signature signature = Signature.getInstance(SIGNATURE_ALGO);
        signature.initSign(privateKey);
        signature.update(data);
        return signature.sign();
    }

    /**
     * verifies an ecdsa signature.
     *
     * @param data the signed data
     * @param signatureBytes the signature
     * @param publicKey the public key
     * @return true if valid, false otherwise
     * @throws GeneralSecurityException if verification fails
     */
    public static boolean verifySignature(byte[] data, byte[] signatureBytes, PublicKey publicKey) throws GeneralSecurityException {
        Signature signature = Signature.getInstance(SIGNATURE_ALGO);
        signature.initVerify(publicKey);
        signature.update(data);
        return signature.verify(signatureBytes);
    }

    /**
     * encodes data to base64 string.
     *
     * @param data the data to encode
     * @return the base64 string
     */
    public static String base64Encode(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    /**
     * decodes base64 string to data.
     *
     * @param data the base64 string
     * @return the decoded data
     */
    public static byte[] base64Decode(String data) {
        return Base64.getDecoder().decode(data);
    }
    
    /**
     * calculates the fingerprint of a public key (sha-256 of encoded key).
     *
     * @param publicKey the public key
     * @return the fingerprint in base64
     * @throws NoSuchAlgorithmException if sha-256 is not available
     */
    public static String calculateFingerprint(PublicKey publicKey) throws NoSuchAlgorithmException {
        return base64Encode(sha256(publicKey.getEncoded()));
    }
}
