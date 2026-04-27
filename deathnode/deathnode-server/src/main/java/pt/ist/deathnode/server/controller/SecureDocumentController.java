package pt.ist.deathnode.server.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import pt.ist.deathnode.crypto.model.SecureEnvelope;
import pt.ist.deathnode.server.controller.dto.SyncPullResponse;
import pt.ist.deathnode.server.controller.dto.SyncHeadResponse;
import pt.ist.deathnode.server.controller.dto.SubmitEnvelopeResponse;
import pt.ist.deathnode.server.model.SecureDocument;
import pt.ist.deathnode.server.service.SecureEnvelopeMapper;
import pt.ist.deathnode.server.service.SecureEnvelopeVerificationService;
import pt.ist.deathnode.server.service.SecureDocumentMapper;
import pt.ist.deathnode.server.service.SecureDocumentService;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;



@RestController
@RequestMapping("/sync")
public class SecureDocumentController {

    private static final Logger log = LoggerFactory.getLogger(SecureDocumentController.class);

    private final SecureDocumentService secureDocumentService;
    private final SecureEnvelopeVerificationService verificationService;
    private final SecureEnvelopeMapper envelopeMapper;
    private final SecureDocumentMapper documentMapper;

    public SecureDocumentController(
            SecureDocumentService secureDocumentService,
            SecureEnvelopeVerificationService verificationService,
            SecureEnvelopeMapper envelopeMapper,
            SecureDocumentMapper documentMapper
    ) {
        this.secureDocumentService = secureDocumentService;
        this.verificationService = verificationService;
        this.envelopeMapper = envelopeMapper;
        this.documentMapper = documentMapper;
    }

    /**
     * submits a new secure envelope to be appended to the node's chain.
     *
     * <p>the server verifies:
     * <ul>
     *   <li>envelope structure and format_version</li>
     *   <li>signature and entry hash</li>
     *   <li>seq_no continuity and prev_entry_hash linkage</li>
     * </ul>
     */
    @PostMapping
    public ResponseEntity<SubmitEnvelopeResponse> submitReport(@RequestBody SecureEnvelope envelope) {
        try {
            Long nodeId = (envelope == null || envelope.getLog() == null) ? null : envelope.getLog().getNodeId();
            Long seqNo = (envelope == null || envelope.getLog() == null) ? null : envelope.getLog().getSeqNo();
            log.info("/sync POST received: nodeId={} seqNo={}", nodeId, seqNo);

            if (verificationService.verify(envelope)) {
                SecureDocument doc = documentMapper.toEntity(envelope);
                SecureDocument saved = secureDocumentService.save(doc);
                int ctLen = saved.getCiphertext() == null ? 0 : saved.getCiphertext().length;
                log.info("Accepted report: nodeId={} seqNo={} stored (dbId={} ciphertextBytes={})", nodeId, seqNo, saved.getId(), ctLen);

                return ResponseEntity.ok(SubmitEnvelopeResponse.accepted());
            } else {
                log.info("Rejected report: nodeId={} seqNo={} (verification failed)", nodeId, seqNo);
                return ResponseEntity.badRequest().body(SubmitEnvelopeResponse.rejected("verification failed"));
            }
        } catch (Exception e) {
            Long nodeId = (envelope == null || envelope.getLog() == null) ? null : envelope.getLog().getNodeId();
            Long seqNo = (envelope == null || envelope.getLog() == null) ? null : envelope.getLog().getSeqNo();
            log.warn("Rejected report: nodeId={} seqNo={} (exception: {})", nodeId, seqNo, e.toString());
            return ResponseEntity.badRequest().body(SubmitEnvelopeResponse.rejected(e.getMessage()));
        }
    }

        /**
         * pulls a node's chain history after a given sequence number.
         *
         * @param nodeId node/chain identifier
         * @param afterSeq return entries with seq_no strictly greater than this
         * @param limit max number of entries to return
         */
    @GetMapping("/{nodeId}")
    public ResponseEntity<SyncPullResponse> pullByNode(
            @PathVariable("nodeId") long nodeId,
            @RequestParam(name = "afterSeq", required = false, defaultValue = "-1") long afterSeq,
            @RequestParam(name = "limit", required = false, defaultValue = "500") int limit
    ) {
        if (nodeId <= 0 || afterSeq < -1 || limit <= 0 || limit > 5000) {
            return ResponseEntity.badRequest().build();
        }

		log.info("Pull request: nodeId={} afterSeq={} limit={}", nodeId, afterSeq, limit);

        List<SecureDocument> docs = secureDocumentService.findAfterSeq(nodeId, afterSeq, limit);
        List<SecureEnvelope> out = new ArrayList<>(docs.size());
        for (SecureDocument doc : docs) {
            out.add(envelopeMapper.toEnvelope(doc));
        }

		log.info("Pull response: nodeId={} afterSeq={} returned={}", nodeId, afterSeq, out.size());
        return ResponseEntity.ok(SyncPullResponse.of(nodeId, afterSeq, out));
    }

    /**
     * Returns the server's current head state for a given node chain.
     *	
     * <p>Clients use this before uploads to decide from which seq_no they should start uploading.
     */
    @GetMapping("/{nodeId}/head")
    public ResponseEntity<SyncHeadResponse> head(@PathVariable("nodeId") long nodeId) {
        if (nodeId <= 0) {
            return ResponseEntity.badRequest().build();
        }

		log.info("/sync/{}/head GET received", nodeId);

        return secureDocumentService.findLastForNode(nodeId)
                .map(last -> {
                    String lastHash = Base64.getEncoder().encodeToString(last.getEntryHash());
                    long lastSeq = last.getSeqNo();
					log.info("/sync/{}/head GET response: lastSeq={} nextSeq={}", nodeId, lastSeq, lastSeq + 1);
                    return ResponseEntity.ok(new SyncHeadResponse(nodeId, lastSeq, lastHash, lastSeq + 1));
                })
				.orElseGet(() -> {
					log.info("/sync/{}/head GET response: empty (nextSeq=0)", nodeId);
					return ResponseEntity.ok(SyncHeadResponse.empty(nodeId));
				});
    }
}
