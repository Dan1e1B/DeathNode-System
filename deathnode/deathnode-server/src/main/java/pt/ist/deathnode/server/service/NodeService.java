package pt.ist.deathnode.server.service;

import org.springframework.stereotype.Service;
import pt.ist.deathnode.server.model.Node;
import pt.ist.deathnode.server.repository.NodeRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * persistence facade for node key material.
 */
@Service
public class NodeService {
    private final NodeRepository nodeRepository;

    public NodeService(NodeRepository nodeRepository) {
        this.nodeRepository = nodeRepository;
    }

    /**
     * retrieves the node by id.
     */
    public Optional<Node> get(long nodeId) {
        return nodeRepository.findById(nodeId);
    }

    /**
     * inserts or updates node key material.
     */
    public Node upsert(Node node) {
        return nodeRepository.save(node);
    }

    /**
     * lists all known node ids.
     */
    public List<Long> listNodeIds() {
        return nodeRepository.findAll().stream()
                .map(Node::getNodeId)
                .sorted(Comparator.naturalOrder())
                .toList();
    }
}
