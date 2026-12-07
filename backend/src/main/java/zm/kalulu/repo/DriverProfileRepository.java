package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.CheckStatus;
import zm.kalulu.domain.DriverProfile;
import zm.kalulu.domain.User;

import java.util.List;
import java.util.Optional;

public interface DriverProfileRepository extends JpaRepository<DriverProfile, Long> {
    Optional<DriverProfile> findByUser(User user);
    List<DriverProfile> findByCheckStatus(CheckStatus status);
    long countByOnlineTrue();
    long countByCheckStatus(CheckStatus status);
}
