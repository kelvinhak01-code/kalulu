package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.Payout;
import zm.kalulu.domain.User;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayoutRepository extends JpaRepository<Payout, Long> {
    Optional<Payout> findByPayeeAndPeriodStart(User payee, LocalDate periodStart);
    List<Payout> findByPayeeOrderByPeriodStartDesc(User payee);
    List<Payout> findTop200ByOrderByPeriodStartDescIdDesc();
}
