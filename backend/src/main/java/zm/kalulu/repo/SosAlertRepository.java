package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.*;

import java.util.List;
import java.util.Optional;

public interface SosAlertRepository extends JpaRepository<SosAlert, Long> {
    List<SosAlert> findTop100ByOrderByCreatedAtDesc();
    long countByResolvedAtIsNull();
    Optional<SosAlert> findFirstByOrderAndRaisedByAndResolvedAtIsNull(Order order, User raisedBy);
}
