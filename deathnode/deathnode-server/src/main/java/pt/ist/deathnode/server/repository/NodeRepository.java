package pt.ist.deathnode.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ist.deathnode.server.model.Node;

public interface NodeRepository extends JpaRepository<Node, Long> {
}
