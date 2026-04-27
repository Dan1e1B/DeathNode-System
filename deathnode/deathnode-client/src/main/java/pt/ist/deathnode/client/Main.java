package pt.ist.deathnode.client;

import pt.ist.deathnode.client.config.NodeConfig;
import pt.ist.deathnode.client.service.NodeService;
import pt.ist.deathnode.client.ui.ConsoleUI;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Option;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Callable;



@Command(name = "deathnode-client", mixinStandardHelpOptions = true, version = "1.0",
        description = "DeathNode Client Node Application",
        subcommands = {Main.NodeReport.class, Main.NodeSync.class})
public class Main implements Callable<Integer> {
    public static void main(String[] args) {
        CommandLine cmd = new CommandLine(new Main());
        cmd.setExecutionExceptionHandler((ex, commandLine, parseResult) -> {
            String message = ex.getMessage();
            if (message == null || message.isBlank()) {
                message = ex.getClass().getSimpleName();
            }

            if (ex instanceof IllegalStateException || ex instanceof IllegalArgumentException || ex instanceof java.nio.file.NoSuchFileException) {
                commandLine.getOut().println("\n==== DeathNode Client ====");
                commandLine.getOut().println(message);
                commandLine.getOut().println("\nCheck: profile.json values and required security files.");
                return 2;
            }

            commandLine.getOut().println("\n==== DeathNode Client ====");
            commandLine.getOut().println("Something went wrong.");
            commandLine.getOut().println(message);
            return 1;
        });

        int exitCode = cmd.execute(args);
        System.exit(exitCode);
    }

    @Override
    public Integer call() throws Exception {
        // Default to interactive UI (more user-friendly than raw subcommands).
        return new ConsoleUI().run();
    }

    @Command(name = "node-report", description = "Create and upload report to server")
    static class NodeReport implements Callable<Integer> {
        @Parameters(index = "0", paramLabel = "input-file", description = "Input JSON file")
        File inputFile;

        @Parameters(index = "1", paramLabel = "node-id", description = "Node ID")
        Long nodeId;

        @Parameters(index = "2", paramLabel = "api-url", description = "API URL")
        String apiUrl;

        @Parameters(index = "3", paramLabel = "key-dir", description = "Keys directory")
        File keyDir;

        @Option(names = {"--keystore-pass"}, description = "Keystore password", defaultValue = "deathnode")
        String keystorePass;

        @Option(names = {"--data-dir"}, description = "Data directory (default: node-data-<nodeId>)")
        File dataDir;

        @Option(names = {"--nodes-truststore", "--trust-store"}, description = "Node signing public keys truststore (PKCS#12, aliases like node-<id>)", defaultValue = "security/nodes/nodes.truststore.p12")
        File nodesTrustStore;

        @Override
        public Integer call() throws Exception {
            String reportJson = Files.readString(inputFile.toPath());

            // Strip BOM if present
            if (reportJson.startsWith("\ufeff")) {
                reportJson = reportJson.substring(1);
            }

            if (apiUrl != null && apiUrl.startsWith("http://")) {
                throw new IllegalArgumentException("Refusing insecure api-url (use https://)");
            }

            Path securityRoot = Paths.get("security");
            Path clientKs = securityRoot.resolve("tls/client/client.p12");
            Path clientTs = securityRoot.resolve("tls/client/client.truststore.p12");

            Path keysRoot = keyDir.toPath();
            Path symKey = keysRoot.resolve("group.symmetric.key");
            if (!Files.exists(symKey)) {
                symKey = keysRoot.resolve(nodeId + ".symmetric.key");
            }
            Path privKey = keysRoot.resolve(nodeId + ".key.pem");
            Path pubKey = keysRoot.resolve(nodeId + ".pub.pem");
            
            // Use default data dir if not specified
            Path dataDirPath = dataDir != null ? dataDir.toPath() : Path.of("data", "deathnode-client", "node-" + nodeId);
            NodeConfig config = new NodeConfig(
                nodeId, 
                apiUrl, 
                dataDirPath, 
                clientKs, 
                clientTs,
                nodesTrustStore.toPath(),
                keystorePass,
                symKey,
                privKey,
                pubKey
            );
            NodeService node = new NodeService(config);
            
            // Create service and upload
            node.createAndUpload(reportJson);  // handles protect+store+upload

            return 0;
        }
    }

    @Command(name = "node-sync", description = "Sync all logs from server")
    static class NodeSync implements Callable<Integer> {
        @Parameters(index = "0", paramLabel = "node-id", description = "Node ID")
        Long nodeId;

        @Parameters(index = "1", paramLabel = "api-url", description = "API URL")
        String apiUrl;

        @Parameters(index = "2", paramLabel = "key-dir", description = "Keys directory")
        File keyDir;

        @Option(names = {"--data-dir"}, description = "Data directory (default: node-data-<nodeId>)")
        File dataDir;

        @Option(names = {"--nodes-truststore", "--trust-store"}, description = "Node signing public keys truststore (PKCS#12, aliases like node-<id>)", defaultValue = "security/nodes/nodes.truststore.p12")
        File nodesTrustStore;

        @Option(names = {"--keystore-pass"}, description = "Keystore password", defaultValue = "deathnode")
        String keystorePass;

        @Override
        public Integer call() throws Exception {

            if (apiUrl != null && apiUrl.startsWith("http://")) {
                throw new IllegalArgumentException("Refusing insecure api-url (use https://)");
            }

            Path securityRoot = Paths.get("security");
            Path clientKs = securityRoot.resolve("tls/client/client.p12");
            Path clientTs = securityRoot.resolve("tls/client/client.truststore.p12");

            Path keysRoot = keyDir.toPath();
            Path symKey = keysRoot.resolve("group.symmetric.key");
            if (!Files.exists(symKey)) {
                symKey = keysRoot.resolve(nodeId + ".symmetric.key");
            }
            Path privKey = keysRoot.resolve(nodeId + ".key.pem");
            Path pubKey = keysRoot.resolve(nodeId + ".pub.pem");
            
            // Use default data dir if not specified
            Path dataDirPath = dataDir != null ? dataDir.toPath() : Path.of("data", "deathnode-client", "node-" + nodeId);
            NodeConfig config = new NodeConfig(
                nodeId, 
                apiUrl, 
                dataDirPath, 
                clientKs, 
                clientTs,
                nodesTrustStore.toPath(),
                keystorePass,
                symKey,
                privKey,
                pubKey
            );

            // Create service and sync
            NodeService node = new NodeService(config);
            
            node.syncAll();
            System.out.println("Sync complete");
            return 0;
        }
    }
}
