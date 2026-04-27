package pt.ist.deathnode.client.service;

import pt.ist.deathnode.crypto.DeathNodeCrypto;
import pt.ist.deathnode.crypto.model.SecureEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import pt.ist.deathnode.client.config.NodeConfig;
import pt.ist.deathnode.client.crypto.KeyLoader;
import pt.ist.deathnode.client.model.LogState;
import pt.ist.deathnode.client.http.ServerClient;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;

public class NodeService {

    private final NodeConfig config;
    private final LocalLogStore store;
    private final DeathNodeCrypto crypto;
    private final ServerClient server;
    private final ObjectMapper mapper = new ObjectMapper();

    public NodeService(NodeConfig config) {
        this.config = config;
        this.store = new LocalLogStore(config.getDataDir());
        this.server = new ServerClient(config.getApiBaseUrl(), config.getKeystore(), config.getTlsTrustStore(), config.getTlsPass());
        this.crypto = new DeathNodeCrypto();
    }

    /** Create, locally store, and upload a new report */
    public void createAndUpload(String reportJson) throws Exception {
        Long nodeId = config.getNodeId();

        // Upload correctness for *this node* depends on knowing what the server currently has.
        // We only do this for the current logged node and only in the upload path.
        try {
            ServerClient.SyncHeadResponse head = server.head(nodeId);
            LogState localState = store.getLastState(nodeId);

            // If server is ahead, pull first so we can build the next entry correctly.
            if (head.lastSeq() > localState.getLastSeq()) {
                syncNode(nodeId);
                localState = store.getLastState(nodeId);
            }

            // If local is ahead (e.g., older client version that persisted before upload),
            // upload the missing local backlog starting from the server's nextSeq.
            if (head.lastSeq() < localState.getLastSeq()) {
                List<SecureEnvelope> allLocal = store.getAllEnvelopes(nodeId);
                long fromSeq = head.nextSeq();
                allLocal.stream()
                        .filter(env -> env.getLog() != null && env.getLog().getNodeId() == nodeId)
                        .filter(env -> env.getLog().getSeqNo() >= fromSeq)
                        .sorted((a, b) -> Long.compare(a.getLog().getSeqNo(), b.getLog().getSeqNo()))
                        .forEach(env -> {
                            try {
                                server.uploadReport(env);
                            } catch (Exception e) {
                                throw new RuntimeException("Backlog upload failed at seq " + env.getLog().getSeqNo() + ": " + e.getMessage(), e);
                            }
                        });
            }
        } catch (Exception ignored) {
            // If we can't reach the server/head endpoint, we'll proceed based on local state.
        }

        LogState state = store.getLastState(nodeId);
        long nextSeq = state.getLastSeq() + 1;
        String prevHash = state.getLastEntryHash() == null ? "" : state.getLastEntryHash();
        SecretKey groupKey = KeyLoader.loadGroupKey(config.getSymKey());
        PrivateKey privateKey = KeyLoader.loadPrivateKey(config.getPrivKey());
        PublicKey publicKey = KeyLoader.loadPublicKey(config.getPubKey());

        JsonNode report = mapper.readTree(reportJson);
        SecureEnvelope env = crypto.protect(report, nodeId, nextSeq, prevHash, groupKey, privateKey, publicKey);

        System.out.printf("Created envelope (node %d seq %d). Local log file: %s%n",
            nodeId,
            nextSeq,
            localNdjsonPath(nodeId));

        // local consistency check
        if (!crypto.check(env, KeyLoader.loadTrustStore(config.getNodesTrustStore(), config.getTlsPass()))) {
            throw new IllegalStateException("Created envelope does not verify");
        }

        // Upload first; only persist locally if the server accepted it.
        // Otherwise we can poison the local state (seq/hash) and make subsequent uploads fail too.
        System.out.printf("Uploading envelope (node %d seq %d) to %s/sync...%n", nodeId, nextSeq, config.getApiBaseUrl());
        server.uploadReport(env);
        System.out.println("Upload OK");
        store.appendEnvelope(env);
		System.out.printf("Stored envelope locally: %s%n", localNdjsonPath(nodeId));
    }

    /** Sync all known logs (including own) */
    public void syncAll() throws Exception {
        // For the current logged node only: if we have local entries the server doesn't yet have,
        // push them first so the system converges on the server as source of truth.
        try {
            syncAndUploadCurrentNodePending();
        } catch (Exception ignored) {
            // Sync should still work as a pull even if head/push isn't available.
        }

        // Start with locally known nodeIds.
        Set<Long> nodeIds = store.listKnownNodeIds();

        // Expand to "every node" using the server directory (via proxy).
        try {
            nodeIds.addAll(server.listNodeIds());
        } catch (Exception ignored) {
            // Fall back to local-only discovery if the directory endpoint is unavailable.
        }

        // Ensure we always include our own nodeId.
        nodeIds.add(config.getNodeId());

        for (Long nodeId : nodeIds) {
            syncNode(nodeId);
        }
    }

    /**
     * For the current logged node only:
     * - ask server head state
     * - pull if server is ahead
     * - upload/push local backlog if local is ahead
     */
    private void syncAndUploadCurrentNodePending() throws Exception {
        Long nodeId = config.getNodeId();
        ServerClient.SyncHeadResponse head = server.head(nodeId);

        LogState localState = store.getLastState(nodeId);
        long localLastSeq = localState.getLastSeq();

        // If server is ahead, pull first.
        if (head.lastSeq() > localLastSeq) {
            syncNode(nodeId);
            localState = store.getLastState(nodeId);
            localLastSeq = localState.getLastSeq();
        }

        // If we have local entries not yet on server, push them.
        if (localLastSeq > head.lastSeq()) {
            List<SecureEnvelope> local = store.getAllEnvelopes(nodeId);
            List<SecureEnvelope> backlog = new ArrayList<>();
            for (SecureEnvelope env : local) {
                if (env == null || env.getLog() == null) {
                    continue;
                }
                if (env.getLog().getNodeId() != nodeId) {
                    continue;
                }
                if (env.getLog().getSeqNo() >= head.nextSeq()) {
                    backlog.add(env);
                }
            }

            backlog.sort(Comparator.comparingLong(a -> a.getLog().getSeqNo()));
            if (!backlog.isEmpty()) {
                String expectedPrev = head.lastEntryHash();
                String actualPrev = backlog.get(0).getLog().getPrevEntryHash();
                if (expectedPrev == null) expectedPrev = "";
                if (actualPrev == null) actualPrev = "";
                if (!actualPrev.equals(expectedPrev)) {
                    throw new IllegalStateException(
                            "Local log diverges from server for node " + nodeId + 
                            " (server lastSeq=" + head.lastSeq() + ")" +
                            ". Expected prevHash='" + expectedPrev + "' but first local backlog entry has prevHash='" + actualPrev + "'." +
                            " Clear local log or resync from server.");
                }

                for (SecureEnvelope env : backlog) {
                    server.uploadReport(env);
                }
            }
        }
    }

    /** Sync a single nodeId with SR3/SR4 checks */
    public void syncNode(Long nodeId) throws Exception {
        LogState state = store.getLastState(nodeId);
        long lastSeq = state.getLastSeq();
        String lastHash = state.getLastEntryHash() == null ? "" : state.getLastEntryHash();

        System.out.printf("Sync: node %d from afterSeq=%d...%n", nodeId, lastSeq);
        List<SecureEnvelope> remote = server.fetchSince(nodeId, lastSeq);
		int accepted = 0;
		int rejected = 0;

        for (SecureEnvelope env : remote) {
            // verify cryptographically
            if (!crypto.check(env, KeyLoader.loadTrustStore(config.getNodesTrustStore(), config.getTlsPass()))) {
                System.err.println("Rejecting envelope (crypto fail) for node " + nodeId);
				rejected++;
                continue;
            }

            long seq = env.getLog().getSeqNo();
            String prev = env.getLog().getPrevEntryHash();

            // SR3/SR4: monotonic + correct chain
            if (seq != lastSeq + 1 || (lastSeq >= 0 && !prev.equals(lastHash))) {
                System.err.printf("Chain gap/inconsistency for node %s at seq %d (expected %d, prevHash=%s, lastHash=%s)%n",
                    nodeId, seq, lastSeq + 1, prev, lastHash);
                
                break;
            }

            store.appendEnvelope(env);
            accepted++;
            lastSeq = seq;
            lastHash = env.getLog().getEntryHash();
        }

        System.out.printf("Sync complete: node %d pulled=%d accepted=%d rejected=%d local=%s%n",
            nodeId,
            remote.size(),
            accepted,
            rejected,
            localNdjsonPath(nodeId));
    }

    private String localNdjsonPath(Long nodeId) {
        return config.getDataDir().resolve("logs").resolve(String.valueOf(nodeId)).resolve("log.ndjson").toString();
    }

    /** Helper to pretty-print a stored envelope by index or latest, if you want */
    public String dumpLatestReport(Long nodeId) throws Exception {
        List<SecureEnvelope> all = store.getAllEnvelopes(nodeId);
        if (all.isEmpty()) return "No reports.";
        SecureEnvelope last = all.get(all.size() - 1);
        JsonNode report = crypto.unprotect(last, KeyLoader.loadGroupKey(config.getSymKey()));
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(report);
    }

    /** Backwards-compatible alias. */
    public void syncLog(Long logId) throws Exception {
        syncNode(logId);
    }
}
