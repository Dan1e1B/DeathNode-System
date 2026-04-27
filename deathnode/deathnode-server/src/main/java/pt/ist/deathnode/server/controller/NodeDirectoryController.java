package pt.ist.deathnode.server.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ist.deathnode.server.service.NodeService;

import java.util.List;

/**
 * Public endpoint to discover which nodeIds exist in the system.
 *
 * <p>Clients use this to sync "from every node" without requiring prior local knowledge.
 */
@RestController
@RequestMapping("/directory")
public class NodeDirectoryController {

    private static final Logger log = LoggerFactory.getLogger(NodeDirectoryController.class);

    private final NodeService nodeService;

    public NodeDirectoryController(NodeService nodeService) {
        this.nodeService = nodeService;
    }

    public record NodeIdListResponse(List<Long> nodeIds) {
    }

    @GetMapping("/nodes")
    public ResponseEntity<NodeIdListResponse> listNodes() {
        List<Long> nodeIds = nodeService.listNodeIds();
        log.info("Node directory: {} nodes", nodeIds.size());
        return ResponseEntity.ok(new NodeIdListResponse(nodeIds));
    }
}
