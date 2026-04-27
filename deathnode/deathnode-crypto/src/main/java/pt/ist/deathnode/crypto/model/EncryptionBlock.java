package pt.ist.deathnode.crypto.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * represents the encryption block in the secure envelope.
 * contains the algorithm, iv, ciphertext, and tag.
 */
public class EncryptionBlock {
    @JsonProperty("alg")
    private String alg = "AES-256-GCM";

    @JsonProperty("iv")
    private String iv;

    @JsonProperty("ciphertext")
    private String ciphertext;

    @JsonProperty("tag")
    private String tag;

    public String getAlg() { return alg; }
    public void setAlg(String alg) { this.alg = alg; }

    public String getIv() { return iv; }
    public void setIv(String iv) { this.iv = iv; }

    public String getCiphertext() { return ciphertext; }
    public void setCiphertext(String ciphertext) { this.ciphertext = ciphertext; }

    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
}
