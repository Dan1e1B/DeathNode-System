package pt.ist.deathnode.crypto.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * represents the secure envelope format.
 * contains the encryption block, log block, and signature block.
 */
public class SecureEnvelope {
    @JsonProperty("format_version")
    private int formatVersion = 1;

    @JsonProperty("encryption")
    private EncryptionBlock encryption;

    @JsonProperty("log")
    private LogBlock log;

    @JsonProperty("signature")
    private SignatureBlock signature;

    public int getFormatVersion() { return formatVersion; }
    public void setFormatVersion(int formatVersion) { this.formatVersion = formatVersion; }

    public EncryptionBlock getEncryption() { return encryption; }
    public void setEncryption(EncryptionBlock encryption) { this.encryption = encryption; }

    public LogBlock getLog() { return log; }
    public void setLog(LogBlock log) { this.log = log; }

    public SignatureBlock getSignature() { return signature; }
    public void setSignature(SignatureBlock signature) { this.signature = signature; }
}
