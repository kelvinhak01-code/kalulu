package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.core.EarningsCalculator;
import zm.kalulu.domain.User;
import zm.kalulu.service.DriverService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/driver")
public class DriverController {
    private final DriverService drivers;

    public DriverController(DriverService drivers) {
        this.drivers = drivers;
    }

    /** Returns {"profile": null} if the driver hasn't submitted details yet. */
    @GetMapping("/profile")
    public Map<String, Object> profile(@AuthenticationPrincipal User driver) {
        Map<String, Object> m = new HashMap<>();
        m.put("profile", drivers.findProfile(driver).map(Views.DriverProfileView::of).orElse(null));
        return m;
    }

    @PutMapping("/profile")
    public Views.DriverProfileView saveProfile(@AuthenticationPrincipal User driver,
                                               @Valid @RequestBody Requests.DriverProfileIn r) {
        return Views.DriverProfileView.of(drivers.saveProfile(driver, r));
    }

    @PostMapping("/online")
    public Views.DriverProfileView online(@AuthenticationPrincipal User driver, @RequestBody Requests.Online r) {
        return Views.DriverProfileView.of(drivers.setOnline(driver, r));
    }

    @PostMapping("/location")
    public Map<String, Boolean> location(@AuthenticationPrincipal User driver, @Valid @RequestBody Requests.Location r) {
        drivers.updateLocation(driver, r);
        return Map.of("ok", true);
    }

    @GetMapping("/jobs")
    public List<Views.JobView> jobs(@AuthenticationPrincipal User driver) {
        return drivers.availableJobs(driver);
    }

    @GetMapping("/jobs/current")
    public Map<String, Object> current(@AuthenticationPrincipal User driver) {
        Map<String, Object> m = new HashMap<>();
        m.put("order", drivers.currentJob(driver).orElse(null));
        return m;
    }

    @PostMapping("/jobs/{id}/accept")
    public Views.OrderView accept(@AuthenticationPrincipal User driver, @PathVariable Long id) {
        return drivers.accept(driver, id);
    }

    @PostMapping("/jobs/{id}/picked-up")
    public Views.OrderView pickedUp(@AuthenticationPrincipal User driver, @PathVariable Long id) {
        return drivers.pickedUp(driver, id);
    }

    @PostMapping("/jobs/{id}/delivered")
    public Views.OrderView delivered(@AuthenticationPrincipal User driver, @PathVariable Long id,
                                     @RequestBody(required = false) Requests.Delivered proof) {
        return drivers.delivered(driver, id, proof);
    }

    @GetMapping("/history")
    public List<Views.OrderView> history(@AuthenticationPrincipal User driver) {
        return drivers.history(driver);
    }

    /** period = WEEKLY, MONTHLY or ANNUAL */
    @GetMapping("/earnings")
    public Views.Earnings earnings(@AuthenticationPrincipal User driver,
                                   @RequestParam(defaultValue = "WEEKLY") EarningsCalculator.Period period) {
        return drivers.earnings(driver, period);
    }
}
