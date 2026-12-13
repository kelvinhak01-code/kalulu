package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.core.PayoutCalculator;
import zm.kalulu.domain.CheckStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import zm.kalulu.domain.User;
import zm.kalulu.service.AdminService;
import zm.kalulu.service.RefundService;
import zm.kalulu.service.SafetyService;
import zm.kalulu.service.PayoutService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;
    private final PayoutService payouts;
    private final SafetyService safety;
    private final RefundService refunds;
    private final KaluluProperties props;

    public AdminController(AdminService admin, PayoutService payouts, SafetyService safety, RefundService refunds,
                           KaluluProperties props) {
        this.safety = safety;
        this.refunds = refunds;
        this.admin = admin;
        this.payouts = payouts;
        this.props = props;
    }

    @GetMapping("/overview")
    public Views.AdminOverview overview() {
        return admin.overview();
    }

    // --- Drivers & background checks

    @GetMapping("/drivers")
    public List<Views.DriverProfileView> drivers(@RequestParam(required = false) CheckStatus status) {
        return admin.drivers(status);
    }

    @PostMapping("/drivers/{id}/review")
    public Views.DriverProfileView review(@PathVariable Long id, @Valid @RequestBody Requests.ReviewDriver r) {
        return admin.reviewDriver(id, r);
    }

    // --- Restaurants

    @GetMapping("/restaurants")
    public List<Views.RestaurantView> restaurants(@RequestParam(required = false) Boolean approved) {
        return admin.restaurants(approved);
    }

    @PostMapping("/restaurants/{id}/approve")
    public Views.RestaurantView approve(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean approved) {
        return admin.approveRestaurant(id, approved);
    }

    @PostMapping("/restaurants/{id}/plan")
    public Views.RestaurantView setPlan(@PathVariable Long id, @Valid @RequestBody Requests.SetPlan r) {
        return admin.setPlan(id, r);
    }

    // --- Users

    @PostMapping("/users/{id}/active")
    public Views.UserView setActive(@PathVariable Long id, @RequestParam boolean active) {
        return admin.setUserActive(id, active);
    }

    // --- Orders

    @GetMapping("/orders")
    public List<Views.OrderView> orders() {
        return admin.recentOrders();
    }

    /** Try a waiting refund again now (it is also retried automatically every 30 minutes). */
    @PostMapping("/orders/{id}/refund")
    public Map<String, Object> refund(@PathVariable Long id) {
        return Map.of("paymentStatus", refunds.refundOrder(id));
    }

    // --- Safety (SOS)

    @GetMapping("/sos")
    public List<Views.SosView> sos() {
        return safety.list();
    }

    @PostMapping("/sos/{id}/resolve")
    public Views.SosView resolveSos(@AuthenticationPrincipal User admin, @PathVariable Long id,
                                    @RequestBody(required = false) Requests.ResolveSos r) {
        return safety.resolve(admin, id, r);
    }

    // --- Payouts (every Sunday)

    @GetMapping("/payouts")
    public List<Views.PayoutView> payouts() {
        return payouts.list();
    }

    /** weekStart must be a Sunday. If empty, the last complete week is used. */
    @PostMapping("/payouts/generate")
    public Map<String, Object> generate(@RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        LocalDate start = weekStart != null ? weekStart
                : PayoutCalculator.lastCompleteWeekStart(LocalDate.now(ZoneId.of(props.timezone())));
        int created = payouts.generateWeek(start).size();
        return Map.of("weekStart", start, "created", created);
    }

    @PostMapping("/payouts/{id}/pay")
    public Views.PayoutView pay(@PathVariable Long id, @RequestBody(required = false) Requests.MarkPaid r) {
        return payouts.pay(id, r == null ? null : r.reference(), r == null ? null : r.note());
    }
}
