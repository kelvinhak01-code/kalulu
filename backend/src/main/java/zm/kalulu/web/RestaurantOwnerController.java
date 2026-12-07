package zm.kalulu.web;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.domain.User;
import zm.kalulu.service.OrderService;
import zm.kalulu.service.RestaurantService;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Restaurant dashboard: set-up, menu slots, incoming orders, stats and plan. */
@RestController
@RequestMapping("/api/restaurant-owner")
public class RestaurantOwnerController {
    private final RestaurantService restaurants;
    private final OrderService orders;

    public RestaurantOwnerController(RestaurantService restaurants, OrderService orders) {
        this.restaurants = restaurants;
        this.orders = orders;
    }

    /** Returns {"restaurant": null} if the owner hasn't set up the restaurant yet. */
    @GetMapping("/restaurant")
    public Map<String, Object> mine(@AuthenticationPrincipal User owner) {
        Map<String, Object> m = new HashMap<>();
        m.put("restaurant", restaurants.findMine(owner).map(Views.RestaurantView::of).orElse(null));
        return m;
    }

    @PutMapping("/restaurant")
    public Views.RestaurantView save(@AuthenticationPrincipal User owner, @Valid @RequestBody Requests.RestaurantIn r) {
        return Views.RestaurantView.of(restaurants.save(owner, r));
    }

    @PostMapping("/restaurant/open")
    public Views.RestaurantView open(@AuthenticationPrincipal User owner, @RequestParam boolean open) {
        return Views.RestaurantView.of(restaurants.setOpen(owner, open));
    }

    @GetMapping("/dashboard")
    public Views.RestaurantDashboard dashboard(@AuthenticationPrincipal User owner) {
        return restaurants.dashboard(owner);
    }

    // --- Menu (slots)

    @GetMapping("/menu")
    public List<Views.MenuItemView> menu(@AuthenticationPrincipal User owner) {
        return restaurants.ownerMenu(owner);
    }

    @PostMapping("/menu")
    public Views.MenuItemView add(@AuthenticationPrincipal User owner, @Valid @RequestBody Requests.MenuItemIn in) {
        return restaurants.addMenuItem(owner, in);
    }

    @PutMapping("/menu/{id}")
    public Views.MenuItemView update(@AuthenticationPrincipal User owner, @PathVariable Long id,
                                     @Valid @RequestBody Requests.MenuItemIn in) {
        return restaurants.updateMenuItem(owner, id, in);
    }

    @DeleteMapping("/menu/{id}")
    public Map<String, Boolean> delete(@AuthenticationPrincipal User owner, @PathVariable Long id) {
        restaurants.deleteMenuItem(owner, id);
        return Map.of("deleted", true);
    }

    // --- Orders

    @GetMapping("/orders/active")
    public List<Views.OrderView> active(@AuthenticationPrincipal User owner) {
        return orders.restaurantActive(restaurants.mine(owner));
    }

    @GetMapping("/orders")
    public List<Views.OrderView> history(@AuthenticationPrincipal User owner) {
        return orders.restaurantHistory(restaurants.mine(owner));
    }

    /** action: accept, preparing, ready, collected (pickup orders), reject */
    @PostMapping("/orders/{id}/{action}")
    public Views.OrderView action(@AuthenticationPrincipal User owner, @PathVariable Long id, @PathVariable String action) {
        return orders.restaurantAction(restaurants.mine(owner), id, action);
    }

    // --- Plan

    @PostMapping("/plan")
    public RestaurantService.PlanChoice choosePlan(@AuthenticationPrincipal User owner,
                                                   @Valid @RequestBody Requests.ChoosePlan r) {
        return restaurants.choosePlan(owner, r.plan());
    }
}
