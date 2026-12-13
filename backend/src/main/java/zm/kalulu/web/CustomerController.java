package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.Notification;
import zm.kalulu.domain.SavedLocation;
import zm.kalulu.domain.User;
import zm.kalulu.repo.NotificationRepository;
import zm.kalulu.repo.SavedLocationRepository;
import zm.kalulu.service.OrderService;
import zm.kalulu.service.RatingService;
import zm.kalulu.service.SafetyService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.util.List;
import java.util.Map;

/** Ordering, tracking, saved places and notifications. Used by customers and businesses. */
@RestController
@RequestMapping("/api")
public class CustomerController {
    private final OrderService orders;
    private final RatingService ratings;
    private final SafetyService safety;
    private final SavedLocationRepository places;
    private final NotificationRepository notifications;

    public CustomerController(OrderService orders, RatingService ratings, SafetyService safety,
                              SavedLocationRepository places, NotificationRepository notifications) {
        this.ratings = ratings;
        this.safety = safety;
        this.orders = orders;
        this.places = places;
        this.notifications = notifications;
    }

    // --- Orders (food, pickup, parcel, city-to-city, bulk, rides)

    @PostMapping("/orders/quote")
    public Views.Quote quote(@AuthenticationPrincipal User user, @Valid @RequestBody Requests.CreateOrder r) {
        return orders.quote(user, r);
    }

    @PostMapping("/orders")
    public Views.CreateOrderResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody Requests.CreateOrder r) {
        return orders.create(user, r);
    }

    @GetMapping("/orders")
    public List<Views.OrderView> mine(@AuthenticationPrincipal User user) {
        return orders.myOrders(user);
    }

    /** Live tracking: the app calls this every few seconds. */
    @GetMapping("/orders/{id}")
    public Views.OrderView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orders.get(user, id);
    }

    @PostMapping("/orders/{id}/cancel")
    public Views.OrderView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return orders.cancelByCustomer(user, id);
    }

    /** Stars after a finished order. Customers, drivers and restaurant owners all use this. */
    @PostMapping("/orders/{id}/rate")
    public Views.OrderView rate(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @Valid @RequestBody Requests.Rate r) {
        return ratings.rate(user, id, r);
    }

    /** SOS during a ride (passenger or driver). Alerts Kalulu staff with the location. */
    @PostMapping("/orders/{id}/sos")
    public Views.SosView sos(@AuthenticationPrincipal User user, @PathVariable Long id,
                             @RequestBody(required = false) Requests.Sos r) {
        return safety.raise(user, id, r);
    }

    // --- Saved places (Navigation feature)

    @GetMapping("/places")
    public List<Views.SavedLocationView> places(@AuthenticationPrincipal User user) {
        return places.findByUserOrderByLabelAsc(user).stream().map(Views.SavedLocationView::of).toList();
    }

    @PostMapping("/places")
    public Views.SavedLocationView addPlace(@AuthenticationPrincipal User user, @Valid @RequestBody Requests.PlaceIn p) {
        SavedLocation s = new SavedLocation();
        s.setUser(user);
        s.setLabel(p.label() == null || p.label().isBlank() ? "Saved place" : p.label());
        s.setAddress(p.address());
        s.setLat(p.lat());
        s.setLng(p.lng());
        return Views.SavedLocationView.of(places.save(s));
    }

    @DeleteMapping("/places/{id}")
    public Map<String, Boolean> deletePlace(@AuthenticationPrincipal User user, @PathVariable Long id) {
        SavedLocation s = places.findById(id).filter(x -> x.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> ApiException.notFound("Place not found"));
        places.delete(s);
        return Map.of("deleted", true);
    }

    // --- Notifications (all roles)

    @GetMapping("/notifications")
    public Map<String, Object> notifications(@AuthenticationPrincipal User user) {
        List<Views.NotificationView> list = notifications.findTop50ByUserOrderByCreatedAtDesc(user)
                .stream().map(Views.NotificationView::of).toList();
        return Map.of("unread", notifications.countByUserAndSeenFalse(user), "items", list);
    }

    @PostMapping("/notifications/seen")
    @Transactional
    public Map<String, Boolean> markSeen(@AuthenticationPrincipal User user) {
        List<Notification> list = notifications.findTop50ByUserOrderByCreatedAtDesc(user);
        list.forEach(n -> n.setSeen(true));
        notifications.saveAll(list);
        return Map.of("ok", true);
    }
}
