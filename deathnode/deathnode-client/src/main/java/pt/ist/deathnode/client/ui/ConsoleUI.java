package pt.ist.deathnode.client.ui;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import pt.ist.deathnode.client.config.NodeConfig;
import pt.ist.deathnode.client.crypto.KeyLoader;
import pt.ist.deathnode.client.service.LocalLogStore;
import pt.ist.deathnode.client.service.NodeService;
import pt.ist.deathnode.crypto.DeathNodeCrypto;
import pt.ist.deathnode.crypto.model.SecureEnvelope;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ConsoleUI {
	private final BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
	private final ObjectMapper mapper = new ObjectMapper();
	private final ClientProfileStore profileStore = new ClientProfileStore();

	public int run() throws Exception {
		Path repoRoot = repoRootOrCwd();
		Path home = defaultHomeDir(repoRoot);
		Path profileFile = home.resolve("profile.json");
		ClientProfile profile = profileStore.loadOrCreate(profileFile);
		requireConfigured(profile, profileFile, repoRoot);

		while (true) {
			println("==== DeathNode Client ====");
			println("Node: " + profile.nodeId + "    API: " + profile.apiUrl);
			println("");
			println("1) Write report");
			println("2) Synchronize");
			println("3) Browse reports");
			println("4) Clear local log");
			println("0) Exit");

			String choice = prompt("Select");
			try {
				switch (choice) {
					case "1" -> writeReport(profile, home, repoRoot);
					case "2" -> synchronize(profile, home, repoRoot);
					case "3" -> browseReports(profile, home, repoRoot);
					case "4" -> clearLocalLog(profile, home);
					case "0" -> {
						println("Bye.");
						return 0;
					}
					default -> println("Invalid option.");
				}
			} catch (Exception e) {
				println("Something went wrong.");
				println(e.toString());
				Throwable cause = e.getCause();
				if (cause != null) {
					println("Cause: " + cause);
				}
			}
			println("");
		}
	}

	private void clearLocalLog(ClientProfile profile, Path home) throws IOException {
		Path dataDir = home.resolve("node-" + profile.nodeId);
		Path logsDir = dataDir.resolve("logs");
		if (!Files.exists(logsDir)) {
			println("No local logs to clear.");
			return;
		}

		println("This will delete local logs under: " + logsDir.toAbsolutePath());
		String confirm = prompt("Type YES to confirm");
		if (!"YES".equals(confirm)) {
			println("Cancelled.");
			return;
		}

		deleteRecursively(logsDir);
		println("Local log cleared.");
	}

	private void writeReport(ClientProfile profile, Path home, Path repoRoot) throws Exception {
		NodeService node = createNodeService(profile, home, repoRoot);
		Map<String, Object> report = promptReport(profile.nodeId);
		String json = mapper.writeValueAsString(report);
		node.createAndUpload(json);
		println("Saved locally and uploaded.");
	}

	private void synchronize(ClientProfile profile, Path home, Path repoRoot) throws Exception {
		NodeService node = createNodeService(profile, home, repoRoot);
		node.syncAll();
		println("Sync complete.");
	}

	private void browseReports(ClientProfile profile, Path home, Path repoRoot) throws Exception {
		Path dataDir = home.resolve("node-" + profile.nodeId);
		LocalLogStore store = new LocalLogStore(dataDir);
		DeathNodeCrypto crypto = new DeathNodeCrypto();

		Path keyDir = resolveAgainstRepoRoot(repoRoot, (profile.keyDir != null ? profile.keyDir : Path.of("security", "nodes")));
		Path symKeyPath = keyDir.resolve("group.symmetric.key");
		var groupKey = KeyLoader.loadGroupKey(symKeyPath);

		List<ReportItem> items = new ArrayList<>();
		for (Long nodeId : store.listKnownNodeIds()) {
			for (SecureEnvelope env : store.getAllEnvelopes(nodeId)) {
				var report = crypto.unprotect(env, groupKey);
				Instant ts = parseTimestamp(report.path("timestamp").asText(null));
				String reportId = report.path("report_id").asText("");
				String reporter = report.path("reporter_pseudonym").asText("");
				String suspect = report.path("content").path("suspect").asText("");
				items.add(new ReportItem(ts, reportId, reporter, suspect, report));
			}
		}

		if (items.isEmpty()) {
			println("No local reports.");
			return;
		}

		items.sort(Comparator.comparing((ReportItem r) -> r.timestamp).reversed());

		while (true) {
			println("==== Reports (newest first) ====");
			for (int i = 0; i < items.size(); i++) {
				ReportItem r = items.get(i);
				String ts = r.timestamp != null ? r.timestamp.toString() : "(no timestamp)";
				String line = String.format("%d) %s  %s  %s  %s", i + 1, ts, safe(r.reportId), safe(r.reporter), safe(r.suspect));
				println(line);
			}
			println("0) Back");

			String choice = prompt("Open");
			if (choice.equals("0")) {
				return;
			}
			int idx;
			try {
				idx = Integer.parseInt(choice) - 1;
			} catch (NumberFormatException e) {
				println("Invalid selection.");
				continue;
			}
			if (idx < 0 || idx >= items.size()) {
				println("Invalid selection.");
				continue;
			}

			println(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(items.get(idx).reportJson));
			println("");
			prompt("Press Enter");
		}
	}

	private NodeService createNodeService(ClientProfile profile, Path home, Path repoRoot) throws IOException {
		// Profile is validated at startup; this is a defensive re-check.
		if (profile.apiUrl == null || profile.apiUrl.isBlank()) {
			throw new IllegalStateException("Missing apiUrl in profile");
		}
		if (profile.apiUrl.startsWith("http://")) {
			throw new IllegalArgumentException("Refusing insecure api-url (use https://)");
		}
		if (profile.nodeId == null) {
			throw new IllegalStateException("Missing nodeId in profile");
		}

		Path securityRoot = repoRoot.resolve("security");
		Path clientKs = securityRoot.resolve("tls/client/client.p12");
		Path clientTs = securityRoot.resolve("tls/client/client.truststore.p12");
		Path nodesTrustStore = securityRoot.resolve("nodes/nodes.truststore.p12");

		Path keyDir = resolveAgainstRepoRoot(repoRoot, (profile.keyDir != null ? profile.keyDir : Path.of("security", "nodes")));
		Path symKey = keyDir.resolve("group.symmetric.key");
		// Legacy symmetric key files are intentionally not supported in the interactive UI.
		Path privKey = keyDir.resolve(profile.nodeId + ".key.pem");
		Path pubKey = keyDir.resolve(profile.nodeId + ".pub.pem");

		Path dataDir = home.resolve("node-" + profile.nodeId);

		NodeConfig config = new NodeConfig(
				profile.nodeId,
				profile.apiUrl,
				dataDir,
				clientKs,
				clientTs,
				nodesTrustStore,
				(profile.keystorePass != null ? profile.keystorePass : "deathnode"),
				symKey,
				privKey,
				pubKey
		);
		return new NodeService(config);
	}

	private static void requireConfigured(ClientProfile profile, Path profileFile, Path repoRoot) {
		List<String> missing = new ArrayList<>();
		if (profile.nodeId == null) {
			missing.add("nodeId");
		}
		if (profile.apiUrl == null || profile.apiUrl.isBlank()) {
			missing.add("apiUrl");
		}
		if (!missing.isEmpty()) {
			throw new IllegalStateException(
					"Missing required config " + missing + ". Edit: " + profileFile + System.lineSeparator() +
					"Example:" + System.lineSeparator() +
					"{\n  \"nodeId\": 1,\n  \"apiUrl\": \"https://<proxy-host>:8081\"\n}"
			);
		}
		if (profile.apiUrl.startsWith("http://")) {
			throw new IllegalStateException(
					"Insecure apiUrl (http://) is not allowed. Edit: " + profileFile
			);
		}

		Path keyDir = resolveAgainstRepoRoot(repoRoot, (profile.keyDir != null ? profile.keyDir : Path.of("security", "nodes")));
		Path groupKey = keyDir.resolve("group.symmetric.key");
		if (!Files.isRegularFile(groupKey)) {
			throw new IllegalStateException(
					"Missing required crypto file: " + groupKey.toAbsolutePath() + System.lineSeparator()
			);
		}
	}

	private Map<String, Object> promptReport(long nodeId) throws IOException {
		println("==== Write report ====");
		println("Enter values field by field. Leave blank if not applicable.");

		String suspect = prompt("Suspect");
		String description = prompt("Description");
		String location = prompt("Location");

		Map<String, Object> content = new LinkedHashMap<>();
		content.put("suspect", suspect);
		content.put("description", description);
		content.put("location", location);

		Map<String, Object> report = new LinkedHashMap<>();
		report.put("report_id", UUID.randomUUID().toString());
		report.put("timestamp", Instant.now().toString());
		report.put("reporter_pseudonym", "node-" + nodeId);
		report.put("content", content);
		report.put("version", 1);
		return report;
	}

	private static Path defaultHomeDir(Path repoRoot) {
		return repoRoot.resolve("data").resolve("deathnode-client");
	}

	private static Path repoRootOrCwd() {
		Path probe = Paths.get("").toAbsolutePath().normalize();
		for (int i = 0; i < 20; i++) {
			if (Files.isDirectory(probe.resolve(".git")) || Files.isRegularFile(probe.resolve("deathnode").resolve("pom.xml"))) {
				return probe;
			}
			Path parent = probe.getParent();
			if (parent == null || parent.equals(probe)) {
				break;
			}
			probe = parent;
		}
		return Paths.get("").toAbsolutePath().normalize();
	}

	private static Path resolveAgainstRepoRoot(Path repoRoot, Path path) {
		if (path == null) return null;
		return path.isAbsolute() ? path : repoRoot.resolve(path);
	}

	private String prompt(String label) throws IOException {
		System.out.print(label + ": ");
		String s = in.readLine();
		return s == null ? "" : s.trim();
	}

	private void println(String s) {
		System.out.println(s);
	}


	private static Instant parseTimestamp(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return Instant.parse(value);
		} catch (DateTimeException e) {
			return null;
		}
	}

	private static String safe(String value) {
		if (value == null) return "";
		return value.replaceAll("\\s+", " ").trim();
	}

	private static void deleteRecursively(Path root) throws IOException {
		if (!Files.exists(root)) {
			return;
		}
		try (var walk = Files.walk(root)) {
			walk.sorted(Comparator.reverseOrder()).forEach(p -> {
				try {
					Files.deleteIfExists(p);
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
			});
		} catch (RuntimeException re) {
			if (re.getCause() instanceof IOException ioe) {
				throw ioe;
			}
			throw re;
		}
	}

	private record ReportItem(Instant timestamp, String reportId, String reporter, String suspect, ObjectNode reportJson) {
		ReportItem(Instant timestamp, String reportId, String reporter, String suspect, com.fasterxml.jackson.databind.JsonNode reportJson) {
			this(timestamp, reportId, reporter, suspect, (ObjectNode) reportJson);
		}
	}
}
