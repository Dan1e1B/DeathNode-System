package pt.ist.deathnode.proxy.abuse;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BanEntryRepository extends JpaRepository<BanEntry, Long> {
}
