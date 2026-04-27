package pt.ist.deathnode.client.crypto;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.*;
import java.util.Base64;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.security.cert.Certificate;

public class KeyLoader {

    public static SecretKey loadGroupKey(Path path) throws Exception {
        byte[] raw;
        try {
            raw = Files.readAllBytes(path);
        } catch (java.nio.file.NoSuchFileException e) {
            throw new IllegalStateException(
                "Missing group symmetric key file: " + path.toAbsolutePath()
            );
        }
        byte[] keyBytes = decodeBase64(raw);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException("Symmetric key must be 32 bytes for AES-256 (got " + keyBytes.length + ")");
        }
        return new SecretKeySpec(keyBytes, "AES");
    }

    public static PrivateKey loadPrivateKey(Path pemFile) throws Exception {
        String pem = Files.readString(pemFile).trim();
        KeyFactory kf = KeyFactory.getInstance("EC");

        if (pem.contains("-----BEGIN PRIVATE KEY-----")) {
            String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] pkcs8 = Base64.getDecoder().decode(base64);
            return kf.generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
        }

        if (pem.contains("-----BEGIN EC PRIVATE KEY-----")) {
            String base64 = pem.replace("-----BEGIN EC PRIVATE KEY-----", "")
                    .replace("-----END EC PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] sec1 = Base64.getDecoder().decode(base64);
            byte[] pkcs8 = wrapSec1EcPrivateKeyP256ToPkcs8(sec1);
            return kf.generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
        }

        throw new IllegalArgumentException("Unsupported private key PEM format: " + pemFile);
    }

    public static PublicKey loadPublicKey(Path pemFile) throws Exception {
        String pem = Files.readString(pemFile);
        String base64 = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                        .replace("-----END PUBLIC KEY-----", "")
                        .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(base64);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(der);
        KeyFactory kf = KeyFactory.getInstance("EC");
        return kf.generatePublic(spec);
    }

    private static byte[] decodeBase64(byte[] in) {
        String s = new String(in).trim();
        // very naive: if it looks like base64, decode; else treat as raw
        if (!s.contains("-----")) {
            try {
                return Base64.getDecoder().decode(s);
            } catch (IllegalArgumentException ignored) { }
        }
        return in;
    }

    public static Map<Long, PublicKey> loadTrustStore(Path truststore, String password) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream is = Files.newInputStream(truststore)) {
            ks.load(is, password.toCharArray());
        }
        Map<Long, PublicKey> result = new HashMap<>();
        Enumeration<String> aliases = ks.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement(); // e.g. "node-1"
            Certificate cert = ks.getCertificate(alias);
            if (cert != null) {
                String idPart;
                if (alias.startsWith("node-")) {
                    idPart = alias.substring("node-".length());
                } else if (alias.matches("\\d+")) {
                    idPart = alias;
                } else {
                    // Ignore unrelated entries (e.g. CA cert alias) in the truststore.
                    continue;
                }

                try {
                    result.put(Long.parseLong(idPart), cert.getPublicKey());
                } catch (NumberFormatException ignored) {
                    // Ignore malformed node aliases instead of crashing.
                }
            }
        }
        return result;
    }

    /**
     * Wraps a SEC1 ECPrivateKey (BEGIN EC PRIVATE KEY) into a PKCS#8 PrivateKeyInfo for prime256v1.
     *
     * <p>This project uses P-256 ECDSA keys for node signing.
     */
    private static byte[] wrapSec1EcPrivateKeyP256ToPkcs8(byte[] sec1Der) {
        // PrivateKeyInfo ::= SEQUENCE {
        //   version                   INTEGER,
        //   privateKeyAlgorithm       AlgorithmIdentifier,
        //   privateKey                OCTET STRING
        // }
        // AlgorithmIdentifier for EC P-256:
        //   ecPublicKey (1.2.840.10045.2.1)
        //   prime256v1 (1.2.840.10045.3.1.7)
        byte[] version = tlv((byte) 0x02, new byte[]{0x00});
        byte[] oidEcPublicKey = new byte[]{0x06, 0x07, 0x2A, (byte) 0x86, 0x48, (byte) 0xCE, 0x3D, 0x02, 0x01};
        byte[] oidPrime256v1 = new byte[]{0x06, 0x08, 0x2A, (byte) 0x86, 0x48, (byte) 0xCE, 0x3D, 0x03, 0x01, 0x07};
        byte[] algId = tlv((byte) 0x30, concat(oidEcPublicKey, oidPrime256v1));
        byte[] privKeyOctet = tlv((byte) 0x04, sec1Der);
        return tlv((byte) 0x30, concat(version, algId, privKeyOctet));
    }

    private static byte[] tlv(byte tag, byte[] value) {
        return concat(new byte[]{tag}, derLength(value.length), value);
    }

    private static byte[] derLength(int len) {
        if (len < 0x80) {
            return new byte[]{(byte) len};
        }
        // long form
        int tmp = len;
        int numBytes = 0;
        while (tmp > 0) {
            numBytes++;
            tmp >>= 8;
        }
        byte[] out = new byte[1 + numBytes];
        out[0] = (byte) (0x80 | numBytes);
        for (int i = numBytes; i > 0; i--) {
            out[i] = (byte) (len & 0xFF);
            len >>= 8;
        }
        return out;
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) {
            total += p.length;
        }
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }
}
