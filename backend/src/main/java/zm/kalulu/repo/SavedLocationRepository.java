package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.SavedLocation;
import zm.kalulu.domain.User;

import java.util.List;

public interface SavedLocationRepository extends JpaRepository<SavedLocation, Long> {
    List<SavedLocation> findByUserOrderByLabelAsc(User user);
}
