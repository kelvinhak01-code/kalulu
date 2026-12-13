package zm.kalulu.web;

import org.springframework.web.bind.annotation.*;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.Offence;
import zm.kalulu.domain.PlanTier;
import zm.kalulu.service.PushService;
import zm.kalulu.service.RestaurantService;
import zm.kalulu.web.dto.Views;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Things anyone can see without logging in. */
@RestController
@RequestMapping("/api/public")
public class PublicController {
    private final RestaurantService restaurants;
    private final KaluluProperties props;
    private final PushService push;

    public PublicController(RestaurantService restaurants, KaluluProperties props, PushService push) {
        this.restaurants = restaurants;
        this.props = props;
        this.push = push;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of(
                "cities", props.cities(),
                "serviceFee", props.pricing().serviceFee(),
                "bikeMaxKg", props.pricing().bikeMaxKg(),
                "carMaxKg", props.pricing().carMaxKg(),
                "offences", Arrays.stream(Offence.values()).map(Enum::name).toList(),
                "emergencyNumber", props.emergencyNumber() == null ? "999" : props.emergencyNumber(),
                "pushEnabled", push.enabled());
    }

    @GetMapping("/plans")
    public List<Views.PlanView> plans() {
        return Arrays.stream(PlanTier.values()).map(Views.PlanView::of).toList();
    }

    @GetMapping("/restaurants")
    public List<Views.RestaurantView> restaurants(@RequestParam(required = false) String city) {
        return restaurants.listPublic(city);
    }

    @GetMapping("/restaurants/{id}")
    public Views.RestaurantView restaurant(@PathVariable Long id) {
        return restaurants.getPublic(id);
    }

    @GetMapping("/restaurants/{id}/menu")
    public List<Views.MenuItemView> menu(@PathVariable Long id) {
        return restaurants.publicMenu(id);
    }
}
