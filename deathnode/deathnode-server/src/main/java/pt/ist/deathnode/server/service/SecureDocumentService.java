package pt.ist.deathnode.server.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ist.deathnode.server.model.SecureDocument;
import pt.ist.deathnode.server.repository.SecureDocumentRepository;

import java.util.List;
import java.util.Optional;

/**
 * persistence facade for stored secure envelopes.
 *
 * <p>supports seq-based pull for a node's chain.
 */
@Service
public class SecureDocumentService {
    private final SecureDocumentRepository secureDocumentRepository;

    public SecureDocumentService(SecureDocumentRepository secureDocumentRepository) {
        this.secureDocumentRepository = secureDocumentRepository;
    }

    /**
     * stores an accepted secure document.
     */
    public SecureDocument save(SecureDocument document) {
        return secureDocumentRepository.save(document);
    }

    /**
     * returns the latest document for a node, if any.
     */
    @Transactional(readOnly = true)
    public Optional<SecureDocument> findLastForNode(long nodeId) {
        return secureDocumentRepository.findTopByNodeIdOrderBySeqNoDesc(nodeId);
    }

    /**
     * returns entries with seq_no > afterSeq ordered ascending.
     */
    @Transactional(readOnly = true)
    public List<SecureDocument> findAfterSeq(long nodeId, long afterSeq, int limit) {
        return secureDocumentRepository.findByNodeIdAndSeqNoGreaterThanOrderBySeqNoAsc(nodeId, afterSeq, PageRequest.of(0, limit));
    }
}
