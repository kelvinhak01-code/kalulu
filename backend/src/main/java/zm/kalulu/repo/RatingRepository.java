package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.*;

import java.util.List;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    List<Rating> findByOrderAndRater(Order order, User rater);
    boolean existsByOrderAndRaterAndTarget(Order order, User rater, RatingTarget target);
}
