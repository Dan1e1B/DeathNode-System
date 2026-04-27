package pt.ist.deathnode.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import pt.ist.deathnode.server.model.SecureDocument;

import java.util.List;
import java.util.Optional;

public interface SecureDocumentRepository
        extends JpaRepository<SecureDocument, Long> {

    List<SecureDocument> findByNodeId(Long nodeId);

    Optional<SecureDocument> findTopByNodeIdOrderBySeqNoDesc(Long nodeId);

    List<SecureDocument> findByNodeIdAndSeqNoGreaterThanOrderBySeqNoAsc(Long nodeId, long seqNo);

    List<SecureDocument> findByNodeIdAndSeqNoGreaterThanOrderBySeqNoAsc(Long nodeId, long seqNo, Pageable pageable);

}

