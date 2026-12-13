package zm.kalulu.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.*;
import zm.kalulu.repo.SosAlertRepository;
import zm.kalulu.repo.UserRepository;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** SOS button: the passenger or driver on a ride alerts Kalulu staff with their location. */
@Service
public class SafetyService {
    private static final Set<OrderStatus> ON_TRIP = EnumSet.of(OrderStatus.DRIVER_ASSIGNED, OrderStatus.PICKED_UP);
    /** SOS still works for a short while after the trip ends (e.g. trouble right after drop-off). */
    private static final Duration AFTER_TRIP = Duration.ofMinutes(30);

    private final SosAlertRepository alerts;
    private final UserRepository users;
    private final OrderService orderService;
    private final NotificationService notifications;

    public SafetyService(SosAlertRepository alerts, UserRepository users, OrderService orderService,
                         NotificationService notifications) {
        this.alerts = alerts;
        this.users = users;
        this.orderService = orderService;
        this.notifications = notifications;
    }

    @Transactional
    public Views.SosView raise(User user, Long orderId, Requests.Sos r) {
        Order o = orderService.find(orderId);
        boolean isCustomer = o.getCustomer().getId().equals(user.getId());
        boolean isDriver = o.getDriver() != null && o.getDriver().getId().equals(user.getId());
        if (!isCustomer && !isDriver) throw ApiException.forbidden("This is not your trip");
        if (o.getServiceType() != ServiceType.RIDE) throw ApiException.bad("SOS is for rides");
        boolean justEnded = o.getStatus() == OrderStatus.DELIVERED && o.getDeliveredAt() != null
                && o.getDeliveredAt().isAfter(Instant.now().minus(AFTER_TRIP));
        if (!ON_TRIP.contains(o.getStatus()) && !justEnded) throw ApiException.bad("This trip is not active");

        // Pressing again updates the same open alert with the newest position.
        SosAlert a = alerts.findFirstByOrderAndRaisedByAndResolvedAtIsNull(o, user).orElse(null);
        boolean isNew = a == null;
        if (isNew) {
            a = new SosAlert();
            a.setOrder(o);
            a.setRaisedBy(user);
        }
        if (r != null && r.lat() != null && r.lng() != null) {
            a.setLat(r.lat());
            a.setLng(r.lng());
        } else if (isNew && o.getDriverLat() != null) {
            a.setLat(o.getDriverLat()); // last known position of the car
            a.setLng(o.getDriverLng());
        }
        a.setUpdatedAt(Instant.now());
        alerts.save(a);

        String who = (isDriver ? "Driver " : "Passenger ") + user.getFullName() + " (" + user.getPhone() + ")";
        String where = a.getLat() == null ? "Location unknown"
                : "Location: https://maps.google.com/?q=" + a.getLat() + "," + a.getLng();
        String title = (isNew ? "SOS: " : "SOS update: ") + "ride " + o.getCode();
        for (User admin : users.findByRoleAndActiveTrue(Role.ADMIN)) {
            notifications.send(admin, title, who + " pressed SOS. " + where, o.getId());
        }
        return Views.SosView.of(a);
    }

    public List<Views.SosView> list() {
        return alerts.findTop100ByOrderByCreatedAtDesc().stream()
                .sorted((x, y) -> Boolean.compare(x.getResolvedAt() != null, y.getResolvedAt() != null)) // open first
                .map(Views.SosView::of).toList();
    }

    @Transactional
    public Views.SosView resolve(User admin, Long id, Requests.ResolveSos r) {
        SosAlert a = alerts.findById(id).orElseThrow(() -> ApiException.notFound("Alert not found"));
        if (a.getResolvedAt() == null) {
            a.setResolvedAt(Instant.now());
            a.setResolvedBy(admin.getFullName());
            a.setNote(r == null ? null : r.note());
            alerts.save(a);
            notifications.send(a.getRaisedBy(), "Kalulu safety team",
                    "Your SOS for ride " + a.getOrder().getCode() + " has been handled.", a.getOrder().getId());
        }
        return Views.SosView.of(a);
    }
}
