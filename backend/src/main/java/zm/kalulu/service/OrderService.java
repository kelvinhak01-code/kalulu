package zm.kalulu.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.core.PricingCalculator;
import zm.kalulu.domain.*;
import zm.kalulu.repo.*;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.*;

/** Creating orders for every service, pricing them, and the restaurant/customer side of the order flow. */
@Service
public class OrderService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orders;
    private final RestaurantRepository restaurants;
    private final MenuItemRepository menuItems;
    private final DriverProfileRepository driverProfiles;
    private final PaymentService paymentService;
    private final NotificationService notifications;
    private final RatingRepository ratings;
    private final ApplicationEventPublisher events;
    private final KaluluProperties props;

    public OrderService(OrderRepository orders, RestaurantRepository restaurants, MenuItemRepository menuItems,
                        DriverProfileRepository driverProfiles, PaymentService paymentService,
                        NotificationService notifications, RatingRepository ratings,
                        ApplicationEventPublisher events, KaluluProperties props) {
        this.ratings = ratings;
        this.events = events;
        this.orders = orders;
        this.restaurants = restaurants;
        this.menuItems = menuItems;
        this.driverProfiles = driverProfiles;
        this.paymentService = paymentService;
        this.notifications = notifications;
        this.props = props;
    }

    // ------------------------------------------------------------------ pricing

    /** Builds an unsaved order with prices filled in. Used for both quotes and real orders. */
    private Order build(User customer, Requests.CreateOrder r) {
        Order o = new Order();
        o.setCustomer(customer);
        o.setServiceType(r.serviceType());
        o.setPaymentMethod(r.paymentMethod());
        o.setNotes(r.notes());
        o.setItemDescription(r.itemDescription());
        o.setRecipientName(r.recipientName());
        o.setRecipientPhone(r.recipientPhone());

        ServiceType type = r.serviceType();
        double weight = r.weightKg() == null ? 0 : r.weightKg();
        o.setWeightKg(r.weightKg());

        BigDecimal itemsTotal = BigDecimal.ZERO;
        List<double[]> route = new ArrayList<>();

        if (type == ServiceType.FOOD_DELIVERY || type == ServiceType.PICKUP) {
            if (r.restaurantId() == null) throw ApiException.bad("Choose a restaurant");
            Restaurant rest = restaurants.findById(r.restaurantId())
                    .filter(Restaurant::isApproved)
                    .orElseThrow(() -> ApiException.notFound("Restaurant not found"));
            if (!rest.isOpen()) throw ApiException.bad(rest.getName() + " is closed right now");
            if (type == ServiceType.PICKUP && !rest.isOffersPickup())
                throw ApiException.bad(rest.getName() + " does not offer pickup");
            if (type == ServiceType.FOOD_DELIVERY && !rest.isOffersDelivery())
                throw ApiException.bad(rest.getName() + " does not offer delivery");
            if (r.items() == null || r.items().isEmpty()) throw ApiException.bad("Your cart is empty");
            o.setRestaurant(rest);

            for (Requests.CartItem ci : r.items()) {
                MenuItem m = menuItems.findById(ci.menuItemId())
                        .filter(x -> x.getRestaurant().getId().equals(rest.getId()) && x.isAvailable())
                        .orElseThrow(() -> ApiException.bad("An item in your cart is no longer available"));
                OrderItem oi = new OrderItem();
                oi.setMenuItemId(m.getId());
                oi.setName(m.getName());
                oi.setUnitPrice(m.getPrice());
                oi.setQuantity(ci.quantity());
                o.getItems().add(oi);
                itemsTotal = itemsTotal.add(m.getPrice().multiply(BigDecimal.valueOf(ci.quantity())));
            }
            o.setPickup(new Place(rest.getName(), rest.getAddress(), rest.getLat(), rest.getLng()));
            if (type == ServiceType.FOOD_DELIVERY) {
                requirePlace(r.dropoff(), "delivery location");
                o.setDropoff(toPlace(r.dropoff()));
                route.add(new double[]{rest.getLat(), rest.getLng()});
                route.add(new double[]{r.dropoff().lat(), r.dropoff().lng()});
            }
        } else {
            requirePlace(r.pickup(), "pickup location");
            requirePlace(r.dropoff(), "drop-off location");
            o.setPickup(toPlace(r.pickup()));
            o.setDropoff(toPlace(r.dropoff()));
            route.add(new double[]{r.pickup().lat(), r.pickup().lng()});
            if (type == ServiceType.RIDE && r.stops() != null) {
                if (r.stops().size() > 3) throw ApiException.bad("You can add up to 3 stops");
                for (Requests.PlaceIn s : r.stops()) {
                    o.getStops().add(toPlace(s));
                    route.add(new double[]{s.lat(), s.lng()});
                }
            }
            route.add(new double[]{r.dropoff().lat(), r.dropoff().lng()});

            if (type == ServiceType.PARCEL || type == ServiceType.CITY_TO_CITY || type == ServiceType.BULK) {
                if (weight <= 0) throw ApiException.bad("Enter the weight of the item(s) in kg");
                if (r.itemDescription() == null || r.itemDescription().isBlank())
                    throw ApiException.bad("Describe what is being sent");
            }
            if (type == ServiceType.CITY_TO_CITY) {
                if (r.fromCity() == null || r.toCity() == null) throw ApiException.bad("Choose both cities");
                if (r.fromCity().equalsIgnoreCase(r.toCity()))
                    throw ApiException.bad("For the same city, use a normal delivery");
                o.setFromCity(r.fromCity());
                o.setToCity(r.toCity());
            }
        }

        KaluluProperties.Pricing pr = props.pricing();
        VehicleType vehicle = PricingCalculator.vehicleFor(type, weight, pr.bikeMaxKg(), pr.carMaxKg());
        double km = route.size() >= 2 ? PricingCalculator.routeKm(route) : 0;
        int extraStops = o.getStops().size();
        BigDecimal fare = PricingCalculator.fare(type, vehicle, km, weight, extraStops);

        o.setVehicleType(vehicle);
        o.setDistanceKm(km);
        o.setItemsTotal(itemsTotal);
        o.setDeliveryFee(fare);
        o.setServiceFee(pr.serviceFee());
        o.setTotal(itemsTotal.add(fare).add(pr.serviceFee()));
        return o;
    }

    public Views.Quote quote(User customer, Requests.CreateOrder r) {
        Order o = build(customer, r);
        return new Views.Quote(o.getServiceType(), o.getVehicleType(), o.getDistanceKm(), o.getItemsTotal(),
                o.getDeliveryFee(), o.getServiceFee(), o.getTotal());
    }

    // ------------------------------------------------------------------ customer

    @Transactional
    public Views.CreateOrderResponse create(User customer, Requests.CreateOrder r) {
        Order o = build(customer, r);
        o.setCode(newCode());
        if (o.needsProofOfDelivery()) o.setDeliveryPin(newPin());
        boolean online = r.paymentMethod() != PaymentMethod.CASH;
        o.setStatus(online ? OrderStatus.PENDING_PAYMENT : OrderStatus.PLACED);
        o.setPaymentStatus(online ? PaymentStatus.PENDING : PaymentStatus.UNPAID);
        orders.save(o);

        String link = null, txRef = null;
        if (online) {
            Payment p = paymentService.startOrderPayment(o);
            link = p.getCheckoutLink();
            txRef = p.getTxRef();
        } else if (o.getRestaurant() != null) {
            notifications.send(o.getRestaurant().getOwner(), "New order " + o.getCode(),
                    "New cash order worth K" + o.getItemsTotal(), o.getId());
        }
        return new Views.CreateOrderResponse(toView(o, customer), link, txRef);
    }

    public List<Views.OrderView> myOrders(User customer) {
        return orders.findByCustomerOrderByCreatedAtDesc(customer).stream().map(o -> toView(o, customer)).toList();
    }

    /** Customer, its restaurant, its driver, or an admin may view an order (used for live tracking). */
    public Views.OrderView get(User user, Long id) {
        Order o = find(id);
        boolean allowed = user.getRole() == Role.ADMIN
                || o.getCustomer().getId().equals(user.getId())
                || (o.getDriver() != null && o.getDriver().getId().equals(user.getId()))
                || (o.getRestaurant() != null && o.getRestaurant().getOwner().getId().equals(user.getId()));
        if (!allowed) throw ApiException.forbidden("This is not your order");
        return toView(o, user);
    }

    @Transactional
    public Views.OrderView cancelByCustomer(User customer, Long id) {
        Order o = find(id);
        if (!o.getCustomer().getId().equals(customer.getId())) throw ApiException.forbidden("This is not your order");
        boolean early = o.getStatus() == OrderStatus.PENDING_PAYMENT || o.getStatus() == OrderStatus.PLACED;
        if (!early || o.getDriver() != null) {
            throw ApiException.bad("This order can no longer be cancelled. Please contact support.");
        }
        cancel(o, "Cancelled by customer");
        return toView(o, customer);
    }

    private void cancel(Order o, String reason) {
        o.setStatus(OrderStatus.CANCELLED);
        if (o.getPaymentStatus() == PaymentStatus.PAID) {
            // Full refund, sent to Flutterwave once this cancellation is saved (see RefundService).
            o.setPaymentStatus(PaymentStatus.REFUND_DUE);
            events.publishEvent(new RefundService.RefundRequested(o.getId()));
        }
        o.setNotes((o.getNotes() == null ? "" : o.getNotes() + " | ") + reason);
        orders.save(o);
        notifications.send(o.getCustomer(), "Order " + o.getCode() + " cancelled", reason, o.getId());
        if (o.getRestaurant() != null) {
            notifications.send(o.getRestaurant().getOwner(), "Order " + o.getCode() + " cancelled", reason, o.getId());
        }
    }

    // ------------------------------------------------------------------ restaurant

    private static final Set<OrderStatus> RESTAURANT_ACTIVE = EnumSet.of(
            OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.PICKED_UP);

    public List<Views.OrderView> restaurantActive(Restaurant r) {
        return orders.findByRestaurantAndStatusInOrderByCreatedAtAsc(r, RESTAURANT_ACTIVE)
                .stream().map(o -> toView(o, r.getOwner())).toList();
    }

    public List<Views.OrderView> restaurantHistory(Restaurant r) {
        return orders.findByRestaurantOrderByCreatedAtDesc(r).stream().map(o -> toView(o, r.getOwner())).toList();
    }

    /** action = accept | preparing | ready | collected | reject */
    @Transactional
    public Views.OrderView restaurantAction(Restaurant r, Long orderId, String action) {
        Order o = find(orderId);
        if (o.getRestaurant() == null || !o.getRestaurant().getId().equals(r.getId()))
            throw ApiException.forbidden("This order is not for your restaurant");
        OrderStatus s = o.getStatus();
        switch (action) {
            case "accept" -> {
                expect(s, OrderStatus.PLACED);
                o.setStatus(OrderStatus.ACCEPTED);
                notifications.send(o.getCustomer(), r.getName() + " accepted your order",
                        "Order " + o.getCode() + " is confirmed.", o.getId());
            }
            case "preparing" -> {
                expect(s, OrderStatus.ACCEPTED);
                o.setStatus(OrderStatus.PREPARING);
                notifications.send(o.getCustomer(), "Your food is being prepared", "Order " + o.getCode(), o.getId());
            }
            case "ready" -> {
                if (s != OrderStatus.ACCEPTED && s != OrderStatus.PREPARING)
                    throw ApiException.bad("Order must be accepted first");
                o.setStatus(OrderStatus.READY);
                String msg = o.getServiceType() == ServiceType.PICKUP
                        ? "Your order " + o.getCode() + " is ready. Go collect it at " + r.getName() + "."
                        : "Your order " + o.getCode() + " is ready and waiting for the driver.";
                notifications.send(o.getCustomer(), "Order ready", msg, o.getId());
                if (o.getDriver() != null) notifications.send(o.getDriver(), "Order ready for pickup", msg, o.getId());
            }
            case "collected" -> {
                if (o.getServiceType() != ServiceType.PICKUP) throw ApiException.bad("Only for pickup orders");
                expect(s, OrderStatus.READY);
                o.setStatus(OrderStatus.COMPLETED);
                o.setDeliveredAt(java.time.Instant.now());
                if (o.getPaymentMethod() == PaymentMethod.CASH) o.setPaymentStatus(PaymentStatus.PAID);
                notifications.send(o.getCustomer(), "Enjoy your meal!", "Thanks for using Kalulu.", o.getId());
            }
            case "reject" -> {
                if (s != OrderStatus.PLACED && s != OrderStatus.ACCEPTED)
                    throw ApiException.bad("This order can no longer be rejected");
                cancel(o, "Rejected by " + r.getName());
                return toView(o, r.getOwner());
            }
            default -> throw ApiException.bad("Unknown action " + action);
        }
        orders.save(o);
        return toView(o, r.getOwner());
    }

    // ------------------------------------------------------------------ helpers

    public Order find(Long id) {
        return orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
    }

    static void expect(OrderStatus actual, OrderStatus expected) {
        if (actual != expected) {
            throw ApiException.bad("Order is " + actual + ", expected " + expected);
        }
    }

    private static void requirePlace(Requests.PlaceIn p, String what) {
        if (p == null || p.lat() == null || p.lng() == null) throw ApiException.bad("Choose the " + what + " on the map");
    }

    private static Place toPlace(Requests.PlaceIn p) {
        return new Place(p.label(), p.address(), p.lat(), p.lng());
    }

    private static String newPin() {
        return String.format("%04d", RANDOM.nextInt(10_000));
    }

    private String newCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("KAL-");
            for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            code = sb.toString();
        } while (orders.existsByCode(code));
        return code;
    }

    /** Admin lists etc.: no PIN, nothing to rate. */
    public Views.OrderView toView(Order o) {
        return toView(o, null);
    }

    /** viewer decides what is personal: the delivery PIN (customer only) and what they can still rate. */
    public Views.OrderView toView(Order o, User viewer) {
        Views.DriverInfo driver = null;
        if (o.getDriver() != null) {
            DriverProfile dp = driverProfiles.findByUser(o.getDriver()).orElse(null);
            driver = new Views.DriverInfo(o.getDriver().getFullName(), o.getDriver().getPhone(),
                    dp == null ? null : dp.getVehicleType(), dp == null ? null : dp.getPlateNumber(),
                    o.getDriver().averageRating(), o.getDriver().getRatingCount());
        }
        boolean isCustomer = viewer != null && o.getCustomer().getId().equals(viewer.getId());
        boolean finished = o.getStatus() == OrderStatus.DELIVERED || o.getStatus() == OrderStatus.COMPLETED;
        Restaurant r = o.getRestaurant();
        return new Views.OrderView(o.getId(), o.getCode(), o.getServiceType(), o.getStatus(),
                r == null ? null : r.getId(), r == null ? null : r.getName(),
                o.getCustomer().getFullName(), o.getCustomer().getPhone(),
                o.getItems().stream().map(i -> new Views.OrderItemView(i.getName(), i.getUnitPrice(), i.getQuantity())).toList(),
                Views.PlaceView.of(o.getPickup()), Views.PlaceView.of(o.getDropoff()),
                o.getStops().stream().map(Views.PlaceView::of).toList(),
                o.getFromCity(), o.getToCity(), o.getWeightKg(), o.getItemDescription(),
                o.getRecipientName(), o.getRecipientPhone(), o.getVehicleType(), o.getDistanceKm(),
                o.getItemsTotal(), o.getDeliveryFee(), o.getServiceFee(), o.getTotal(),
                o.getPaymentMethod(), o.getPaymentStatus(), o.getNotes(),
                driver, o.getDriverLat(), o.getDriverLng(), o.getDriverLocationAt(),
                o.getCreatedAt(), o.getDeliveredAt(),
                o.needsProofOfDelivery() && o.getDeliveryPin() != null,
                isCustomer && !finished && o.getStatus() != OrderStatus.CANCELLED ? o.getDeliveryPin() : null,
                o.getProofMethod(), FileService.privatePath(o.getProofPhotoKey()),
                o.getCustomer().averageRating(), canRate(o, viewer));
    }

    /** Which sides of a finished order this person may still rate. */
    public List<RatingTarget> canRate(Order o, User viewer) {
        if (viewer == null) return List.of();
        if (o.getStatus() != OrderStatus.DELIVERED && o.getStatus() != OrderStatus.COMPLETED) return List.of();
        List<RatingTarget> allowed = new ArrayList<>();
        if (o.getCustomer().getId().equals(viewer.getId())) {
            if (o.getDriver() != null) allowed.add(RatingTarget.DRIVER);
            if (o.getRestaurant() != null) allowed.add(RatingTarget.RESTAURANT);
        } else if ((o.getDriver() != null && o.getDriver().getId().equals(viewer.getId()))
                || (o.getRestaurant() != null && o.getRestaurant().getOwner().getId().equals(viewer.getId()))) {
            allowed.add(RatingTarget.CUSTOMER);
        }
        if (allowed.isEmpty()) return allowed;
        for (Rating r : ratings.findByOrderAndRater(o, viewer)) allowed.remove(r.getTarget());
        return allowed;
    }
}
