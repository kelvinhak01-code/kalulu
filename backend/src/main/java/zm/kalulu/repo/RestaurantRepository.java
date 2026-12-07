package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.PlanTier;
import zm.kalulu.domain.Restaurant;
import zm.kalulu.domain.User;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {
    Optional<Restaurant> findByOwner(User owner);
    List<Restaurant> findByApprovedTrueOrderByNameAsc();
    List<Restaurant> findByApprovedTrueAndCityIgnoreCaseOrderByNameAsc(String city);
    List<Restaurant> findByApprovedOrderByCreatedAtDesc(boolean approved);
    List<Restaurant> findByPlanNotAndPlanPaidUntilBefore(PlanTier plan, LocalDate date);
    long countByApprovedFalse();
}
