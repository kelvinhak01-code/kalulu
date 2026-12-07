package zm.kalulu.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.*;
import zm.kalulu.repo.MenuItemRepository;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.RestaurantRepository;
import zm.kalulu.repo.UserRepository;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/** Restaurant set-up, menu slots, plans and the restaurant dashboard. */
@Service
public class RestaurantService {
    private static final Logger log = LoggerFactory.getLogger(RestaurantService.class);
    private static final Set<OrderStatus> ACTIVE = EnumSet.of(OrderStatus.PLACED, OrderStatus.ACCEPTED,
            OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.PICKED_UP);

    private final RestaurantRepository restaurants;
    private final MenuItemRepository menuItems;
    private final OrderRepository orders;
    private final UserRepository users;
    private final PaymentService paymentService;
    private final NotificationService notifications;
    private final KaluluProperties props;

    public RestaurantService(RestaurantRepository restaurants, MenuItemRepository menuItems, OrderRepository orders,
                             UserRepository users, PaymentService paymentService,
                             NotificationService notifications, KaluluProperties props) {
        this.restaurants = restaurants;
        this.menuItems = menuItems;
        this.orders = orders;
        this.users = users;
        this.paymentService = paymentService;
        this.notifications = notifications;
        this.props = props;
    }

    // ---------------------------------------------------------------- public

    public List<Views.RestaurantView> listPublic(String city) {
        List<Restaurant> list = city == null || city.isBlank()
                ? restaurants.findByApprovedTrueOrderByNameAsc()
                : restaurants.findByApprovedTrueAndCityIgnoreCaseOrderByNameAsc(city);
        // Paying restaurants are shown first (part of what their plan buys)
        return list.stream()
                .sorted(Comparator.comparing((Restaurant r) -> -r.getPlan().ordinal()).thenComparing(Restaurant::getName))
                .map(Views.RestaurantView::of).toList();
    }

    public Views.RestaurantView getPublic(Long id) {
        return Views.RestaurantView.of(restaurants.findById(id).filter(Restaurant::isApproved)
                .orElseThrow(() -> ApiException.notFound("Restaurant not found")));
    }

    public List<Views.MenuItemView> publicMenu(Long restaurantId) {
        Restaurant r = restaurants.findById(restaurantId).filter(Restaurant::isApproved)
                .orElseThrow(() -> ApiException.notFound("Restaurant not found"));
        return menuItems.findByRestaurantAndAvailableTrueOrderByCategoryAscNameAsc(r)
                .stream().map(Views.MenuItemView::of).toList();
    }

    // ---------------------------------------------------------------- owner

    public Restaurant mine(User owner) {
        return restaurants.findByOwner(owner)
                .orElseThrow(() -> ApiException.notFound("Set up your restaurant first"));
    }

    public Optional<Restaurant> findMine(User owner) {
        return restaurants.findByOwner(owner);
    }

    @Transactional
    public Restaurant save(User owner, Requests.RestaurantIn r) {
        Restaurant x = restaurants.findByOwner(owner).orElseGet(Restaurant::new);
        boolean isNew = x.getId() == null;
        if (r.lat() == null || r.lng() == null) throw ApiException.bad("Pin your restaurant on the map");
        x.setOwner(owner);
        x.setName(r.name());
        x.setDescription(r.description());
        x.setAddress(r.address());
        x.setLat(r.lat());
        x.setLng(r.lng());
        x.setCity(r.city());
        x.setImageUrl(r.imageUrl());
        if (r.offersDelivery() != null) x.setOffersDelivery(r.offersDelivery());
        if (r.offersPickup() != null) x.setOffersPickup(r.offersPickup());
        // Payout details are only changed when the owner sends new ones
        if (r.payoutNumber() != null && !r.payoutNumber().isBlank()) x.setPayoutNumber(r.payoutNumber());
        if (r.payoutNetwork() != null && !r.payoutNetwork().isBlank()) x.setPayoutNetwork(r.payoutNetwork());
        restaurants.save(x);
        if (isNew) {
            for (User admin : users.findAll()) {
                if (admin.getRole() == Role.ADMIN) {
                    notifications.send(admin, "New restaurant to approve", x.getName(), null);
                }
            }
        }
        return x;
    }

    @Transactional
    public Restaurant setOpen(User owner, boolean open) {
        Restaurant r = mine(owner);
        r.setOpen(open);
        return restaurants.save(r);
    }

    public List<Views.MenuItemView> ownerMenu(User owner) {
        return menuItems.findByRestaurantOrderByCategoryAscNameAsc(mine(owner))
                .stream().map(Views.MenuItemView::of).toList();
    }

    /** Adding a menu item uses a slot. Free = 15, Standard = 25, Plus = 45, Premium/Pro = unlimited. */
    @Transactional
    public Views.MenuItemView addMenuItem(User owner, Requests.MenuItemIn in) {
        Restaurant r = mine(owner);
        long used = menuItems.countByRestaurant(r);
        if (!r.getPlan().unlimited() && used >= r.getPlan().slots) {
            throw ApiException.bad("You have used all " + r.getPlan().slots + " slots on the "
                    + r.getPlan().name() + " plan. Upgrade your plan to add more items.");
        }
        MenuItem m = new MenuItem();
        m.setRestaurant(r);
        apply(m, in);
        return Views.MenuItemView.of(menuItems.save(m));
    }

    @Transactional
    public Views.MenuItemView updateMenuItem(User owner, Long itemId, Requests.MenuItemIn in) {
        MenuItem m = ownedItem(owner, itemId);
        apply(m, in);
        return Views.MenuItemView.of(menuItems.save(m));
    }

    @Transactional
    public void deleteMenuItem(User owner, Long itemId) {
        menuItems.delete(ownedItem(owner, itemId));
    }

    private MenuItem ownedItem(User owner, Long itemId) {
        Restaurant r = mine(owner);
        return menuItems.findById(itemId).filter(m -> m.getRestaurant().getId().equals(r.getId()))
                .orElseThrow(() -> ApiException.notFound("Menu item not found"));
    }

    private static void apply(MenuItem m, Requests.MenuItemIn in) {
        m.setName(in.name());
        m.setDescription(in.description());
        m.setCategory(in.category());
        m.setPrice(in.price());
        m.setImageUrl(in.imageUrl());
        if (in.available() != null) m.setAvailable(in.available());
    }

    // ---------------------------------------------------------------- plans

    public record PlanChoice(Views.RestaurantView restaurant, String paymentLink, String txRef, String message) {}

    @Transactional
    public PlanChoice choosePlan(User owner, PlanTier plan) {
        Restaurant r = mine(owner);
        if (plan == PlanTier.FREE) {
            long used = menuItems.countByRestaurant(r);
            if (used > PlanTier.FREE.slots) {
                throw ApiException.bad("Remove items first: the Free plan has " + PlanTier.FREE.slots
                        + " slots and you have " + used + " items.");
            }
            r.setPlan(PlanTier.FREE);
            r.setPlanPaidUntil(null);
            restaurants.save(r);
            return new PlanChoice(Views.RestaurantView.of(r), null, null, "You are now on the Free plan.");
        }
        if (plan.customPrice) {
            r.setProRequested(true);
            restaurants.save(r);
            for (User admin : users.findAll()) {
                if (admin.getRole() == Role.ADMIN) {
                    notifications.send(admin, "PRO plan request", r.getName() + " wants the PRO plan. Call "
                            + r.getOwner().getPhone(), null);
                }
            }
            return new PlanChoice(Views.RestaurantView.of(r), null, null,
                    "Thank you! Our team will call you to agree the PRO package (K50,000 - K150,000).");
        }
        Payment p = paymentService.startPlanPayment(r, plan);
        return new PlanChoice(Views.RestaurantView.of(r), p.getCheckoutLink(), p.getTxRef(),
                "Complete the payment of K" + plan.price + " to activate " + plan.name() + ".");
    }

    /** Every day at 01:00: paid plans that ran out go back to FREE, and extra menu items are hidden. */
    @Scheduled(cron = "0 0 1 * * *", zone = "Africa/Lusaka")
    @Transactional
    public void expirePlans() {
        LocalDate today = LocalDate.now(ZoneId.of(props.timezone()));
        for (Restaurant r : restaurants.findByPlanNotAndPlanPaidUntilBefore(PlanTier.FREE, today)) {
            log.info("Plan expired for restaurant {}", r.getName());
            r.setPlan(PlanTier.FREE);
            r.setPlanPaidUntil(null);
            restaurants.save(r);
            List<MenuItem> items = menuItems.findByRestaurantOrderByCreatedAtAsc(r);
            for (int i = PlanTier.FREE.slots; i < items.size(); i++) {
                items.get(i).setAvailable(false);
            }
            menuItems.saveAll(items);
            notifications.send(r.getOwner(), "Your plan has expired",
                    "You are now on the Free plan. Renew to show all your menu items again.", null);
        }
    }

    // ---------------------------------------------------------------- dashboard

    public Views.RestaurantDashboard dashboard(User owner) {
        Restaurant r = mine(owner);
        ZoneId zone = ZoneId.of(props.timezone());
        LocalDate today = LocalDate.now(zone);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        LocalDate from = monthStart.isBefore(today.minusDays(6)) ? monthStart : today.minusDays(6);

        List<Order> recent = orders.findByRestaurantAndCreatedAtAfter(r, from.atStartOfDay(zone).toInstant())
                .stream().filter(o -> o.getStatus() != OrderStatus.PENDING_PAYMENT).toList();

        long todayCount = 0, weekCount = 0, monthCount = 0, active = 0;
        BigDecimal sales = BigDecimal.ZERO;
        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (int i = 6; i >= 0; i--) perDay.put(today.minusDays(i), 0L);
        Map<String, Long> itemQty = new HashMap<>();

        for (Order o : recent) {
            LocalDate d = o.getCreatedAt().atZone(zone).toLocalDate();
            boolean counted = o.getStatus() != OrderStatus.CANCELLED;
            if (!counted) continue;
            if (d.equals(today)) todayCount++;
            if (!d.isBefore(weekStart)) weekCount++;
            if (!d.isBefore(monthStart)) {
                monthCount++;
                if (o.getStatus() == OrderStatus.DELIVERED || o.getStatus() == OrderStatus.COMPLETED) {
                    sales = sales.add(o.getItemsTotal());
                }
                for (OrderItem it : o.getItems()) itemQty.merge(it.getName(), (long) it.getQuantity(), Long::sum);
            }
            if (ACTIVE.contains(o.getStatus())) active++;
            perDay.computeIfPresent(d, (k, v) -> v + 1);
        }
        List<Views.CountByDay> days = perDay.entrySet().stream()
                .map(e -> new Views.CountByDay(e.getKey(), e.getValue())).toList();
        List<Views.TopItem> top = itemQty.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(5)
                .map(e -> new Views.TopItem(e.getKey(), e.getValue())).collect(Collectors.toList());
        int used = (int) menuItems.countByRestaurant(r);
        return new Views.RestaurantDashboard(Views.RestaurantView.of(r), todayCount, weekCount, monthCount, sales,
                active, used, r.getPlan().unlimited() ? null : r.getPlan().slots, days, top);
    }
}
