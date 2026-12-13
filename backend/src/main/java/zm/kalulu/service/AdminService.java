package zm.kalulu.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.*;
import zm.kalulu.repo.*;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.math.BigDecimal;
import java.time.*;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;

/** Kalulu staff tools: background checks, approving restaurants, PRO plans, overview numbers. */
@Service
public class AdminService {
    private final UserRepository users;
    private final DriverProfileRepository drivers;
    private final RestaurantRepository restaurants;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final NotificationService notifications;
    private final OrderService orderService;
    private final SosAlertRepository sos;
    private final KaluluProperties props;

    public AdminService(UserRepository users, DriverProfileRepository drivers, RestaurantRepository restaurants,
                        OrderRepository orders, PaymentRepository payments, NotificationService notifications,
                        OrderService orderService, SosAlertRepository sos, KaluluProperties props) {
        this.sos = sos;
        this.users = users;
        this.drivers = drivers;
        this.restaurants = restaurants;
        this.orders = orders;
        this.payments = payments;
        this.notifications = notifications;
        this.orderService = orderService;
        this.props = props;
    }

    public Views.AdminOverview overview() {
        ZoneId zone = ZoneId.of(props.timezone());
        LocalDate today = LocalDate.now(zone);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();

        BigDecimal fees = orders.findByStatusInAndDeliveredAtBetween(
                        EnumSet.of(OrderStatus.DELIVERED, OrderStatus.COMPLETED), monthStart, Instant.now().plusSeconds(1))
                .stream().map(Order::getServiceFee).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal plans = payments.findByPurposeAndStatusAndPaidAtAfter(PaymentPurpose.PLAN, PaymentStatus.PAID, monthStart)
                .stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new Views.AdminOverview(
                users.countByRole(Role.CUSTOMER), users.countByRole(Role.BUSINESS),
                users.countByRole(Role.RESTAURANT), users.countByRole(Role.DRIVER),
                orders.countByCreatedAtAfter(dayStart), drivers.countByOnlineTrue(),
                drivers.countByCheckStatus(CheckStatus.PENDING), restaurants.countByApprovedFalse(),
                fees, plans, sos.countByResolvedAtIsNull(), orders.countByPaymentStatus(PaymentStatus.REFUND_DUE));
    }

    public List<Views.DriverProfileView> drivers(CheckStatus status) {
        List<DriverProfile> list = status == null ? drivers.findAll() : drivers.findByCheckStatus(status);
        return list.stream().map(Views.DriverProfileView::of).toList();
    }

    /**
     * Records the background check result. If ANY listed offence is found
     * (theft, murder, domestic violence, rape, trafficking, serious assault...), the driver is rejected.
     */
    @Transactional
    public Views.DriverProfileView reviewDriver(Long profileId, Requests.ReviewDriver r) {
        DriverProfile d = drivers.findById(profileId).orElseThrow(() -> ApiException.notFound("Driver not found"));
        boolean hasOffences = r.flaggedOffences() != null && !r.flaggedOffences().isEmpty();
        if (r.decision() == CheckStatus.CLEARED && hasOffences) {
            throw ApiException.bad("A driver with a disqualifying offence cannot be cleared");
        }
        if (r.decision() == CheckStatus.CLEARED && !d.isConsentToBackgroundCheck()) {
            throw ApiException.bad("Driver has not consented to the background check");
        }
        d.setCheckStatus(r.decision());
        d.setFlaggedOffences(hasOffences
                ? r.flaggedOffences().stream().map(Enum::name).collect(Collectors.joining(",")) : null);
        d.setCheckNotes(r.notes());
        d.setCheckedAt(Instant.now());
        if (r.decision() != CheckStatus.CLEARED) d.setOnline(false);
        drivers.save(d);
        notifications.send(d.getUser(),
                r.decision() == CheckStatus.CLEARED ? "You're approved!" : "Background check update",
                r.decision() == CheckStatus.CLEARED
                        ? "Your background check is complete. You can now go online and accept jobs."
                        : "Unfortunately we cannot approve you to drive with Kalulu at this time.", null);
        return Views.DriverProfileView.of(d);
    }

    public List<Views.RestaurantView> restaurants(Boolean approved) {
        List<Restaurant> list = approved == null ? restaurants.findAll() : restaurants.findByApprovedOrderByCreatedAtDesc(approved);
        return list.stream().map(Views.RestaurantView::of).toList();
    }

    @Transactional
    public Views.RestaurantView approveRestaurant(Long id, boolean approved) {
        Restaurant r = restaurants.findById(id).orElseThrow(() -> ApiException.notFound("Restaurant not found"));
        r.setApproved(approved);
        restaurants.save(r);
        notifications.send(r.getOwner(), approved ? "Your restaurant is live!" : "Restaurant hidden",
                approved ? r.getName() + " is now visible to customers on Kalulu."
                        : r.getName() + " is not visible to customers. Contact Kalulu support.", null);
        return Views.RestaurantView.of(r);
    }

    /** For PRO deals (or manual payments): staff set the plan directly after payment is agreed. */
    @Transactional
    public Views.RestaurantView setPlan(Long id, Requests.SetPlan r) {
        Restaurant x = restaurants.findById(id).orElseThrow(() -> ApiException.notFound("Restaurant not found"));
        int months = r.months() == null || r.months() < 1 ? 1 : r.months();
        x.setPlan(r.plan());
        x.setPlanPaidUntil(r.plan() == PlanTier.FREE ? null
                : LocalDate.now(ZoneId.of(props.timezone())).plusDays((long) props.pricing().planDays() * months));
        if (r.plan() == PlanTier.PRO) x.setProRequested(false);
        restaurants.save(x);
        notifications.send(x.getOwner(), "Plan updated", "You are now on the " + r.plan().name() + " plan.", null);
        return Views.RestaurantView.of(x);
    }

    @Transactional
    public Views.UserView setUserActive(Long userId, boolean active) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        if (u.getRole() == Role.ADMIN) throw ApiException.bad("Admins cannot be suspended here");
        u.setActive(active);
        users.save(u);
        if (!active) drivers.findByUser(u).ifPresent(d -> { d.setOnline(false); drivers.save(d); });
        return Views.UserView.of(u);
    }

    public List<Views.OrderView> recentOrders() {
        return orders.findTop100ByOrderByCreatedAtDesc().stream().map(orderService::toView).toList();
    }
}
