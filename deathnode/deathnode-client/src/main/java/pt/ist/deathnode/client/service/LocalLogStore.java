package pt.ist.deathnode.client.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.client.model.LogState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;

public class LocalLogStore {

    private final Path baseDir;
    private final ObjectMapper mapper = new ObjectMapper();

    public LocalLogStore(Path baseDir) {
        this.baseDir = baseDir;
    }

    private Path logsDir() {
        return baseDir.resolve("logs");
    }

    private Path nodeDir(Long nodeId) {
        return logsDir().resolve(String.valueOf(nodeId));
    }

    private Path stateFile(Long nodeId) {
        return nodeDir(nodeId).resolve("state.json");
    }

    private Path logNdjsonFile(Long nodeId) {
        return nodeDir(nodeId).resolve("log.ndjson");
    }

    public LogState getLastState(Long nodeId) throws IOException {
        Path p = stateFile(nodeId);
        if (!Files.exists(p)) {
            // No entries yet. The first valid seq_no in the protocol is 0.
            // Using -1 here ensures nextSeq = lastSeq + 1 yields 0.
            return new LogState(nodeId, -1L, "");
        }
        return mapper.readValue(p.toFile(), LogState.class);
    }

    public void saveState(LogState state) throws IOException {
        Files.createDirectories(nodeDir(state.getNodeId()));
        Path target = stateFile(state.getNodeId());
        Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), state);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public List<SecureEnvelope> getAllEnvelopes(Long nodeId) throws IOException {
        Path ndjson = logNdjsonFile(nodeId);
        if (Files.exists(ndjson)) {
            List<SecureEnvelope> out = new ArrayList<>();
            try (var lines = Files.lines(ndjson)) {
                lines.filter(l -> !l.isBlank()).forEach(line -> {
                    try {
                        out.add(mapper.readValue(line, SecureEnvelope.class));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            } catch (UncheckedIOException uioe) {
                throw uioe.getCause();
            }
            return out;
        }
        return new ArrayList<>();
    }

    public void appendEnvelope(SecureEnvelope env) throws IOException {
        Long nodeId = env.getLog().getNodeId();
        Files.createDirectories(nodeDir(nodeId));

        Path ndjson = logNdjsonFile(nodeId);

        Files.writeString(ndjson, mapper.writeValueAsString(env) + System.lineSeparator(),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);

        // update state
        LogState state = new LogState(nodeId, env.getLog().getSeqNo(), env.getLog().getEntryHash()
        );
        saveState(state);
    }

    /** list of known nodeIds = files that end with -state.json */
    public Set<Long> listKnownNodeIds() throws IOException {
        Set<Long> ids = new HashSet<>();
        if (!Files.exists(baseDir)) return ids;

        // New layout: baseDir/logs/<nodeId>/state.json
        Path logs = logsDir();
        if (Files.exists(logs)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(logs)) {
                for (Path p : ds) {
                    if (!Files.isDirectory(p)) {
                        continue;
                    }
                    Path state = p.resolve("state.json");
                    if (Files.exists(state)) {
                        try {
                            ids.add(Long.parseLong(p.getFileName().toString()));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
        return ids;
    }

    /** Backwards-compatible alias. */
    public Set<Long> listKnownLogs() throws IOException {
        return listKnownNodeIds();
    }
}
