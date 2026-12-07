package zm.kalulu.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.core.PayoutCalculator;
import zm.kalulu.domain.*;
import zm.kalulu.repo.DriverProfileRepository;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.PayoutRepository;
import zm.kalulu.repo.RestaurantRepository;
import zm.kalulu.web.dto.Views;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/**
 * Weekly payouts every Sunday.
 * Drivers are paid for the trips/deliveries they finished from last Sunday to Saturday.
 * Restaurants are paid the food sales for the same week.
 */
@Service
public class PayoutService {
    private static final Logger log = LoggerFactory.getLogger(PayoutService.class);
    private static final Set<OrderStatus> DONE = EnumSet.of(OrderStatus.DELIVERED, OrderStatus.COMPLETED);

    private final OrderRepository orders;
    private final PayoutRepository payouts;
    private final DriverProfileRepository driverProfiles;
    private final RestaurantRepository restaurants;
    private final FlutterwaveClient flutterwave;
    private final NotificationService notifications;
    private final KaluluProperties props;

    public PayoutService(OrderRepository orders, PayoutRepository payouts, DriverProfileRepository driverProfiles,
                         RestaurantRepository restaurants, FlutterwaveClient flutterwave,
                         NotificationService notifications, KaluluProperties props) {
        this.orders = orders;
        this.payouts = payouts;
        this.driverProfiles = driverProfiles;
        this.restaurants = restaurants;
        this.flutterwave = flutterwave;
        this.notifications = notifications;
        this.props = props;
    }

    /** Runs automatically every Sunday at 06:00 Lusaka time. */
    @Scheduled(cron = "0 0 6 * * SUN", zone = "Africa/Lusaka")
    public void sundayRun() {
        LocalDate weekStart = PayoutCalculator.lastCompleteWeekStart(LocalDate.now(ZoneId.of(props.timezone())));
        List<Payout> created = generateWeek(weekStart);
        log.info("Sunday payouts: created {} payouts for week starting {}", created.size(), weekStart);
        if (flutterwave.transfersEnabled()) {
            for (Payout p : created) {
                try {
                    pay(p.getId(), null, "Automatic Sunday payout");
                } catch (Exception e) {
                    log.warn("Automatic payout {} failed: {}", p.getId(), e.getMessage());
                }
            }
        }
    }

    /** Creates payouts for the week starting on the given Sunday. Running it twice does not double-pay. */
    @Transactional
    public List<Payout> generateWeek(LocalDate weekStart) {
        if (weekStart.getDayOfWeek() != DayOfWeek.SUNDAY) {
            throw ApiException.bad("Payout weeks start on a Sunday");
        }
        ZoneId zone = ZoneId.of(props.timezone());
        Instant from = weekStart.atStartOfDay(zone).toInstant();
        Instant to = weekStart.plusDays(7).atStartOfDay(zone).toInstant();
        LocalDate weekEnd = weekStart.plusDays(6);

        List<Order> done = orders.findByStatusInAndDeliveredAtBetween(DONE, from, to);

        // Group jobs per driver and per restaurant
        Map<Long, List<PayoutCalculator.Job>> driverJobs = new HashMap<>();
        Map<Long, User> driverUsers = new HashMap<>();
        Map<Long, List<PayoutCalculator.Job>> restJobs = new HashMap<>();
        Map<Long, User> restOwners = new HashMap<>();

        for (Order o : done) {
            boolean cash = o.getPaymentMethod() == PaymentMethod.CASH;
            if (o.getDriver() != null) {
                driverUsers.put(o.getDriver().getId(), o.getDriver());
                driverJobs.computeIfAbsent(o.getDriver().getId(), k -> new ArrayList<>())
                        .add(new PayoutCalculator.Job(o.getDeliveryFee(), cash ? o.getTotal() : BigDecimal.ZERO));
            }
            if (o.getRestaurant() != null) {
                User owner = o.getRestaurant().getOwner();
                restOwners.put(owner.getId(), owner);
                // Cash at the counter (pickup) stays with the restaurant
                boolean cashAtCounter = cash && o.getServiceType() == ServiceType.PICKUP;
                restJobs.computeIfAbsent(owner.getId(), k -> new ArrayList<>())
                        .add(new PayoutCalculator.Job(o.getItemsTotal(), cashAtCounter ? o.getTotal() : BigDecimal.ZERO));
            }
        }

        List<Payout> created = new ArrayList<>();
        driverJobs.forEach((id, jobs) -> createIfMissing(driverUsers.get(id), PayeeType.DRIVER, weekStart, weekEnd, jobs)
                .ifPresent(created::add));
        restJobs.forEach((id, jobs) -> createIfMissing(restOwners.get(id), PayeeType.RESTAURANT, weekStart, weekEnd, jobs)
                .ifPresent(created::add));
        return created;
    }

    private Optional<Payout> createIfMissing(User payee, PayeeType type, LocalDate start, LocalDate end,
                                             List<PayoutCalculator.Job> jobs) {
        if (payouts.findByPayeeAndPeriodStart(payee, start).isPresent()) return Optional.empty();
        PayoutCalculator.Result res = PayoutCalculator.calculate(jobs);
        Payout p = new Payout();
        p.setPayee(payee);
        p.setPayeeType(type);
        p.setPeriodStart(start);
        p.setPeriodEnd(end);
        p.setJobs(res.jobs());
        p.setGross(res.gross());
        p.setCashCollected(res.cashCollected());
        p.setNet(res.net());
        payouts.save(p);
        String msg = res.net().signum() >= 0
                ? "K" + res.net() + " for " + res.jobs() + " jobs (" + start + " to " + end + ")."
                : "You owe Kalulu K" + res.net().negate() + " from cash collected this week. Please settle it.";
        notifications.send(payee, "Weekly payout", msg, null);
        return Optional.of(p);
    }

    public List<Views.PayoutView> list() {
        return payouts.findTop200ByOrderByPeriodStartDescIdDesc().stream().map(Views.PayoutView::of).toList();
    }

    /** Pays one payout: automatically via Flutterwave Transfers if enabled, otherwise records a manual payment. */
    @Transactional
    public Views.PayoutView pay(Long payoutId, String reference, String note) {
        Payout p = payouts.findById(payoutId).orElseThrow(() -> ApiException.notFound("Payout not found"));
        if (p.getStatus() == PayoutStatus.PAID) throw ApiException.bad("Already paid");

        if (flutterwave.transfersEnabled() && p.getNet().signum() > 0 && (reference == null || reference.isBlank())) {
            String[] mm = mobileMoney(p);
            try {
                reference = "KAL-PAY-" + p.getId();
                flutterwave.transferToMobileMoney(mm[0], mm[1], p.getNet(), reference, p.getPayee().getFullName(),
                        "Kalulu weekly payout " + p.getPeriodStart());
            } catch (ApiException e) {
                p.setStatus(PayoutStatus.FAILED);
                p.setNote(e.getMessage());
                payouts.save(p);
                throw e;
            }
        }
        p.setStatus(PayoutStatus.PAID);
        p.setReference(reference);
        p.setNote(note);
        p.setPaidAt(Instant.now());
        payouts.save(p);
        notifications.send(p.getPayee(), "Payout sent", "K" + p.getNet() + " has been paid to you.", null);
        return Views.PayoutView.of(p);
    }

    private String[] mobileMoney(Payout p) {
        if (p.getPayeeType() == PayeeType.DRIVER) {
            DriverProfile d = driverProfiles.findByUser(p.getPayee())
                    .orElseThrow(() -> ApiException.bad("Driver has no profile"));
            return new String[]{d.getMobileMoneyNetwork(), d.getMobileMoneyNumber()};
        }
        Restaurant r = restaurants.findByOwner(p.getPayee())
                .orElseThrow(() -> ApiException.bad("Restaurant not found"));
        return new String[]{r.getPayoutNetwork(), r.getPayoutNumber()};
    }
}
