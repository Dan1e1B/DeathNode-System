package pt.ist.deathnode.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;
import pt.ist.deathnode.crypto.DeathNodeCrypto;
import pt.ist.deathnode.crypto.model.SecureEnvelope;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.nio.file.Files;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * main entry point for the deathnode cli.
 * provides commands to protect, check, and unprotect reports, as well as generate keys.
 */
@Command(name = "deathnode-cli", mixinStandardHelpOptions = true, version = "1.0",
        description = "DeathNode Secure Document CLI",
        subcommands = {Main.Protect.class, Main.Check.class, Main.Unprotect.class, Main.KeyGen.class})
public class Main implements Callable<Integer> {

    public static void main(String[] args) {
        int exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public Integer call() throws Exception {
        CommandLine.usage(this, System.out);
        return 0;
    }

    /**
     * command to protect a report.
     */
    @Command(name = "protect", description = "Protect a report")
    static class Protect implements Callable<Integer> {
        @Parameters(index = "0", paramLabel = "input-file", description = "Input JSON file")
        File inputFile;

        @Parameters(index = "1", paramLabel = "dummy-key", description = "AES group key file")
        File keyFile;

        @Parameters(index = "2", paramLabel = "output-file", description = "Output file")
        File outputFile;

        @Parameters(index = "3", paramLabel = "priv-key", description = "Private Key file")
        File privKeyFile;

        @Parameters(index = "4", paramLabel = "node-id", description = "Node ID")
        long nodeId;

        @Parameters(index = "5", paramLabel = "seq", description = "Sequence number")
        long seqNo;

        @Parameters(index = "6", paramLabel = "prev-hash", description = "Previous entry hash")
        String prevHash;

        @Override
        public Integer call() throws Exception {
            DeathNodeCrypto crypto = new DeathNodeCrypto();
            ObjectMapper mapper = new ObjectMapper();

            // read input
            JsonNode report = mapper.readTree(inputFile);

            // read keys
            byte[] keyBytes = Base64.getDecoder().decode(Files.readAllBytes(keyFile.toPath()));
            SecretKeySpec groupKey = new SecretKeySpec(keyBytes, "AES");

            byte[] privKeyBytes = Base64.getDecoder().decode(Files.readAllBytes(privKeyFile.toPath()));
            KeyFactory kf = KeyFactory.getInstance("EC");
            PrivateKey privateKey = kf.generatePrivate(new PKCS8EncodedKeySpec(privKeyBytes));

            // protect
            SecureEnvelope envelope = crypto.protect(report, nodeId, seqNo, prevHash, groupKey, privateKey);

            // write output
            mapper.writerWithDefaultPrettyPrinter().writeValue(outputFile, envelope);
            System.out.println("protected report written to " + outputFile.getPath());
            return 0;
        }
    }

    /**
     * command to check a protected report.
     */
    @Command(name = "check", description = "Check a protected report")
    static class Check implements Callable<Integer> {
        @Parameters(index = "0", paramLabel = "input-file", description = "Input protected file")
        File inputFile;

        @Parameters(index = "1", paramLabel = "trust-store", description = "Directory containing public keys")
        File trustStoreDir;

        @Override
        public Integer call() throws Exception {
            DeathNodeCrypto crypto = new DeathNodeCrypto();
            ObjectMapper mapper = new ObjectMapper();

            // read envelope
            SecureEnvelope envelope = mapper.readValue(inputFile, SecureEnvelope.class);

            // load trust store
            Map<Long, PublicKey> trustStore = new HashMap<>();
            if (trustStoreDir.isDirectory()) {
                File[] files = trustStoreDir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.getName().endsWith(".pub")) {
                            long nodeId = Long.parseLong(f.getName().replace(".pub", ""));
                            byte[] pubKeyBytes = Base64.getDecoder().decode(Files.readAllBytes(f.toPath()));
                            KeyFactory kf = KeyFactory.getInstance("EC");
                            PublicKey pubKey = kf.generatePublic(new X509EncodedKeySpec(pubKeyBytes));
                            trustStore.put(nodeId, pubKey);
                        }
                    }
                }
            }

            // check
            boolean valid = crypto.check(envelope, trustStore);
            if (valid) {
                System.out.println("VALID");
                return 0;
            } else {
                System.err.println("INVALID");
                return 1;
            }
        }
    }

    /**
     * command to unprotect (decrypt) a report.
     */
    @Command(name = "unprotect", description = "Unprotect (decrypt) a report")
    static class Unprotect implements Callable<Integer> {
        @Parameters(index = "0", paramLabel = "input-file", description = "Input protected file")
        File inputFile;

        @Parameters(index = "1", paramLabel = "dummy-key", description = "AES group key file")
        File keyFile;

        @Parameters(index = "2", paramLabel = "output-file", description = "Output JSON file")
        File outputFile;

        @Override
        public Integer call() throws Exception {
            DeathNodeCrypto crypto = new DeathNodeCrypto();
            ObjectMapper mapper = new ObjectMapper();

            // read envelope
            SecureEnvelope envelope = mapper.readValue(inputFile, SecureEnvelope.class);

            // read key
            byte[] keyBytes = Base64.getDecoder().decode(Files.readAllBytes(keyFile.toPath()));
            SecretKeySpec groupKey = new SecretKeySpec(keyBytes, "AES");

            // unprotect
            JsonNode report = crypto.unprotect(envelope, groupKey);

            // write output
            mapper.writerWithDefaultPrettyPrinter().writeValue(outputFile, report);
            System.out.println("decrypted report written to " + outputFile.getPath());
            return 0;
        }
    }

    /**
     * command to generate test keys.
     */
    @Command(name = "keygen", description = "Generate test keys")
    static class KeyGen implements Callable<Integer> {
        @Parameters(index = "0", description = "Output directory")
        File outputDir;

        @Override
        public Integer call() throws Exception {
            if (!outputDir.exists()) outputDir.mkdirs();

            // aes key
            KeyGenerator kg = KeyGenerator.getInstance("AES");
            kg.init(256);
            SecretKey sk = kg.generateKey();
            Files.write(new File(outputDir, "group.key").toPath(), Base64.getEncoder().encode(sk.getEncoded()));

            // ec keys
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(256);
            KeyPair kp = kpg.generateKeyPair();
            
            Files.write(new File(outputDir, "node.priv").toPath(), Base64.getEncoder().encode(kp.getPrivate().getEncoded()));
            Files.write(new File(outputDir, "node.pub").toPath(), Base64.getEncoder().encode(kp.getPublic().getEncoded()));
            
            System.out.println("keys generated in " + outputDir.getPath());
            return 0;
        }
    }
}
