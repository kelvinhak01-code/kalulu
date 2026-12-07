package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.MenuItem;
import zm.kalulu.domain.Restaurant;

import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    List<MenuItem> findByRestaurantOrderByCategoryAscNameAsc(Restaurant restaurant);
    List<MenuItem> findByRestaurantAndAvailableTrueOrderByCategoryAscNameAsc(Restaurant restaurant);
    List<MenuItem> findByRestaurantOrderByCreatedAtAsc(Restaurant restaurant);
    long countByRestaurant(Restaurant restaurant);
}
