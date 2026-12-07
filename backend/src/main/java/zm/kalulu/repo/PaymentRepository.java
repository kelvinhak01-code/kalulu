package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByTxRef(String txRef);
    List<Payment> findByPurposeAndStatusAndPaidAtAfter(PaymentPurpose purpose, PaymentStatus status, Instant after);
}
