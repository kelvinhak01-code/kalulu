package zm.kalulu.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import zm.kalulu.domain.*;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByCustomerOrderByCreatedAtDesc(User customer);
    List<Order> findByRestaurantOrderByCreatedAtDesc(Restaurant restaurant);
    List<Order> findByRestaurantAndStatusInOrderByCreatedAtAsc(Restaurant restaurant, Collection<OrderStatus> statuses);
    List<Order> findByRestaurantAndCreatedAtAfter(Restaurant restaurant, Instant after);
    List<Order> findByDriverOrderByCreatedAtDesc(User driver);
    Optional<Order> findFirstByDriverAndStatusIn(User driver, Collection<OrderStatus> statuses);
    List<Order> findByDriverIsNullAndStatusInAndVehicleType(Collection<OrderStatus> statuses, VehicleType vehicleType);
    List<Order> findByDriverAndStatusAndDeliveredAtBetween(User driver, OrderStatus status, Instant from, Instant to);
    List<Order> findByDriverAndStatus(User driver, OrderStatus status);
    List<Order> findByRestaurantAndStatusInAndDeliveredAtBetween(Restaurant r, Collection<OrderStatus> statuses, Instant from, Instant to);
    List<Order> findByStatusInAndDeliveredAtBetween(Collection<OrderStatus> statuses, Instant from, Instant to);
    List<Order> findTop100ByOrderByCreatedAtDesc();
    long countByCreatedAtAfter(Instant after);
    boolean existsByCode(String code);
    long countByPaymentStatus(PaymentStatus status);
    List<Order> findByPaymentStatus(PaymentStatus status);
}
