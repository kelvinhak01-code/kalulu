package zm.kalulu.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.core.EarningsCalculator;
import zm.kalulu.core.PricingCalculator;
import zm.kalulu.domain.*;
import zm.kalulu.repo.DriverProfileRepository;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.PayoutRepository;
import zm.kalulu.web.dto.Requests;
import zm.kalulu.web.dto.Views;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/** Everything a driver does: sign-up details, going online, taking jobs, earnings. */
@Service
public class DriverService {
    /** Jobs a driver can take, before they are assigned. */
    private static final Set<OrderStatus> FOOD_OPEN = EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY);
    private static final Set<OrderStatus> OTHER_OPEN = EnumSet.of(OrderStatus.PLACED);
    /** A driver's current job is in one of these. */
    private static final Set<OrderStatus> DRIVER_ACTIVE = EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.PREPARING,
            OrderStatus.READY, OrderStatus.DRIVER_ASSIGNED, OrderStatus.PICKED_UP);

    private final DriverProfileRepository profiles;
    private final OrderRepository orders;
    private final PayoutRepository payouts;
    private final OrderService orderService;
    private final NotificationService notifications;
    private final FileService files;
    private final KaluluProperties props;

    public DriverService(DriverProfileRepository profiles, OrderRepository orders, PayoutRepository payouts,
                         OrderService orderService, NotificationService notifications, FileService files,
                         KaluluProperties props) {
        this.files = files;
        this.profiles = profiles;
        this.orders = orders;
        this.payouts = payouts;
        this.orderService = orderService;
        this.notifications = notifications;
        this.props = props;
    }

    public DriverProfile profile(User driver) {
        return profiles.findByUser(driver)
                .orElseThrow(() -> ApiException.notFound("Please complete your driver details first"));
    }

    public Optional<DriverProfile> findProfile(User driver) {
        return profiles.findByUser(driver);
    }

    /** Driver submits vehicle, licence and police clearance details. Goes to admin for background check. */
    @Transactional
    public DriverProfile saveProfile(User driver, Requests.DriverProfileIn r) {
        DriverProfile p = profiles.findByUser(driver).orElseGet(DriverProfile::new);
        boolean changedIdentity = p.getId() != null && (
                !Objects.equals(p.getLicenceNumber(), r.licenceNumber())
                || !Objects.equals(p.getNrcNumber(), r.nrcNumber())
                || !Objects.equals(p.getPoliceClearanceNumber(), r.policeClearanceNumber())
                || changed(p.getLicencePhotoKey(), r.licencePhotoKey())
                || changed(p.getNrcPhotoKey(), r.nrcPhotoKey())
                || changed(p.getPoliceClearancePhotoKey(), r.policeClearancePhotoKey()));
        if (r.vehicleType() != VehicleType.BIKE && (r.plateNumber() == null || r.plateNumber().isBlank())) {
            throw ApiException.bad("Enter the number plate of your car/truck");
        }
        // Document photos: new ones must belong to this driver. Missing ones keep the old photo.
        String licencePhoto = docPhoto(driver, r.licencePhotoKey(), p.getLicencePhotoKey());
        String nrcPhoto = docPhoto(driver, r.nrcPhotoKey(), p.getNrcPhotoKey());
        String policePhoto = docPhoto(driver, r.policeClearancePhotoKey(), p.getPoliceClearancePhotoKey());
        if (licencePhoto == null || nrcPhoto == null || policePhoto == null) {
            throw ApiException.bad("Add photos of your driver's licence, NRC and police clearance");
        }
        p.setLicencePhotoKey(licencePhoto);
        p.setNrcPhotoKey(nrcPhoto);
        p.setPoliceClearancePhotoKey(policePhoto);
        p.setUser(driver);
        p.setVehicleType(r.vehicleType());
        p.setPlateNumber(r.plateNumber());
        p.setLicenceNumber(r.licenceNumber());
        p.setNrcNumber(r.nrcNumber());
        p.setPoliceClearanceNumber(r.policeClearanceNumber());
        p.setConsentToBackgroundCheck(true);
        p.setConsentAt(Instant.now());
        p.setCity(r.city());
        p.setMobileMoneyNumber(r.mobileMoneyNumber());
        p.setMobileMoneyNetwork(r.mobileMoneyNetwork());
        if (p.getId() == null || changedIdentity) {
            p.setCheckStatus(CheckStatus.PENDING); // new or changed documents must be checked again
            p.setOnline(false);
        }
        return profiles.save(p);
    }

    private static boolean changed(String old, String incoming) {
        return incoming != null && !incoming.isBlank() && !incoming.equals(old);
    }

    private String docPhoto(User driver, String incoming, String existing) {
        if (incoming == null || incoming.isBlank() || incoming.equals(existing)) return existing;
        return files.requireOwn(driver, incoming, FileKind.DRIVER_DOC).getFileKey();
    }

    @Transactional
    public DriverProfile setOnline(User driver, Requests.Online r) {
        DriverProfile p = profile(driver);
        if (r.online() && !p.canWork()) {
            throw ApiException.forbidden(p.getCheckStatus() == CheckStatus.REJECTED
                    ? "Your background check was not successful. Contact Kalulu support."
                    : "Your background check is still being reviewed. We will notify you.");
        }
        p.setOnline(r.online());
        if (r.lat() != null && r.lng() != null) {
            p.setLat(r.lat());
            p.setLng(r.lng());
        }
        p.setLastSeen(Instant.now());
        return profiles.save(p);
    }

    /** The app sends the driver's GPS position every few seconds. Customers see it on the tracking map. */
    @Transactional
    public void updateLocation(User driver, Requests.Location loc) {
        DriverProfile p = profile(driver);
        p.setLat(loc.lat());
        p.setLng(loc.lng());
        p.setLastSeen(Instant.now());
        profiles.save(p);
        orders.findFirstByDriverAndStatusIn(driver, DRIVER_ACTIVE).ifPresent(o -> {
            o.setDriverLat(loc.lat());
            o.setDriverLng(loc.lng());
            o.setDriverLocationAt(Instant.now());
            orders.save(o);
        });
    }

    /** Open jobs near the driver that match their vehicle (bike, car or truck). */
    public List<Views.JobView> availableJobs(User driver) {
        DriverProfile p = profile(driver);
        if (!p.canWork() || !p.isOnline()) return List.of();
        List<Order> candidates = new ArrayList<>();
        for (Order o : orders.findByDriverIsNullAndStatusInAndVehicleType(FOOD_OPEN, p.getVehicleType())) {
            if (o.getServiceType() == ServiceType.FOOD_DELIVERY) candidates.add(o);
        }
        for (Order o : orders.findByDriverIsNullAndStatusInAndVehicleType(OTHER_OPEN, p.getVehicleType())) {
            if (o.getServiceType() != ServiceType.FOOD_DELIVERY && o.getServiceType() != ServiceType.PICKUP) {
                candidates.add(o);
            }
        }
        List<Views.JobView> jobs = new ArrayList<>();
        for (Order o : candidates) {
            double km = (p.getLat() == null || o.getPickup() == null || o.getPickup().getLat() == null) ? 0
                    : PricingCalculator.haversineKm(p.getLat(), p.getLng(), o.getPickup().getLat(), o.getPickup().getLng());
            if (km <= props.pricing().jobRadiusKm()) {
                jobs.add(new Views.JobView(orderService.toView(o, driver), Math.round(km * 10) / 10.0));
            }
        }
        jobs.sort(Comparator.comparingDouble(Views.JobView::kmToPickup));
        return jobs;
    }

    public Optional<Views.OrderView> currentJob(User driver) {
        return orders.findFirstByDriverAndStatusIn(driver, DRIVER_ACTIVE).map(o -> orderService.toView(o, driver));
    }

    @Transactional
    public Views.OrderView accept(User driver, Long orderId) {
        DriverProfile p = profile(driver);
        if (!p.canWork() || !p.isOnline()) throw ApiException.forbidden("Go online to accept jobs");
        if (orders.findFirstByDriverAndStatusIn(driver, DRIVER_ACTIVE).isPresent()) {
            throw ApiException.bad("Finish your current job first");
        }
        Order o = orderService.find(orderId);
        if (o.getDriver() != null) throw ApiException.conflict("Another driver already took this job");
        if (o.getVehicleType() != p.getVehicleType()) throw ApiException.bad("This job needs a " + o.getVehicleType());
        boolean open = o.getServiceType() == ServiceType.FOOD_DELIVERY
                ? FOOD_OPEN.contains(o.getStatus()) : OTHER_OPEN.contains(o.getStatus());
        if (!open || o.getServiceType() == ServiceType.PICKUP) throw ApiException.bad("This job is no longer available");

        o.setDriver(driver);
        if (o.getServiceType() != ServiceType.FOOD_DELIVERY) o.setStatus(OrderStatus.DRIVER_ASSIGNED);
        o.setDriverLat(p.getLat());
        o.setDriverLng(p.getLng());
        o.setDriverLocationAt(Instant.now());
        orders.saveAndFlush(o); // @Version makes this fail if another driver accepted at the same moment

        String what = o.getServiceType() == ServiceType.RIDE ? "Your driver" : "A driver";
        notifications.send(o.getCustomer(), what + " is on the way",
                driver.getFullName() + " (" + p.getVehicleType() + (p.getPlateNumber() == null ? "" : ", " + p.getPlateNumber())
                        + ") accepted order " + o.getCode(), o.getId());
        return orderService.toView(o, driver);
    }

    @Transactional
    public Views.OrderView pickedUp(User driver, Long orderId) {
        Order o = own(driver, orderId);
        if (o.getServiceType() == ServiceType.FOOD_DELIVERY) {
            OrderService.expect(o.getStatus(), OrderStatus.READY);
        } else {
            OrderService.expect(o.getStatus(), OrderStatus.DRIVER_ASSIGNED);
        }
        o.setStatus(OrderStatus.PICKED_UP);
        orders.save(o);
        notifications.send(o.getCustomer(),
                o.getServiceType() == ServiceType.RIDE ? "Trip started" : "Your order has been picked up",
                "Track it live in the app. Order " + o.getCode(), o.getId());
        return orderService.toView(o, driver);
    }

    private static final int MAX_PIN_TRIES = 5;

    /**
     * Drop-off. Deliveries need proof: the customer's 4-digit PIN, or a photo when nobody is there.
     * noRollbackFor keeps the wrong-PIN counter when we reply with an error.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Views.OrderView delivered(User driver, Long orderId, Requests.Delivered proof) {
        Order o = own(driver, orderId);
        OrderService.expect(o.getStatus(), OrderStatus.PICKED_UP);
        String pin = proof == null || proof.pin() == null ? "" : proof.pin().trim();
        String photoKey = proof == null ? null : proof.photoKey();

        if (o.needsProofOfDelivery() && o.getDeliveryPin() != null) {
            if (photoKey != null && !photoKey.isBlank()) {
                StoredFile photo = files.requireOwn(driver, photoKey, FileKind.DELIVERY_PROOF);
                files.attachToOrder(photo, o.getId());
                o.setProofPhotoKey(photo.getFileKey());
                o.setProofMethod("PHOTO");
            } else if (!pin.isEmpty()) {
                if (o.getPinAttempts() >= MAX_PIN_TRIES) {
                    throw ApiException.bad("Too many wrong PINs. Take a photo of the delivery instead.");
                }
                boolean match = MessageDigest.isEqual(pin.getBytes(StandardCharsets.UTF_8),
                        o.getDeliveryPin().getBytes(StandardCharsets.UTF_8));
                if (!match) {
                    o.setPinAttempts(o.getPinAttempts() + 1);
                    orders.save(o);
                    int left = MAX_PIN_TRIES - o.getPinAttempts();
                    throw ApiException.bad(left > 0
                            ? "Wrong PIN. " + left + (left == 1 ? " try" : " tries") + " left."
                            : "Wrong PIN. Take a photo of the delivery instead.");
                }
                o.setProofMethod("PIN");
            } else {
                throw ApiException.bad("Enter the customer's 4-digit PIN, or take a photo if nobody is there");
            }
        }

        o.setStatus(OrderStatus.DELIVERED);
        o.setDeliveredAt(Instant.now());
        if (o.getPaymentMethod() == PaymentMethod.CASH) o.setPaymentStatus(PaymentStatus.PAID);
        orders.save(o);
        String body = "PHOTO".equals(o.getProofMethod())
                ? "The driver left a photo at the drop-off. See it in your order " + o.getCode() + "."
                : "Thanks for using Kalulu. Order " + o.getCode();
        notifications.send(o.getCustomer(),
                o.getServiceType() == ServiceType.RIDE ? "You have arrived" : "Delivered!", body, o.getId());
        if (o.getRestaurant() != null) {
            notifications.send(o.getRestaurant().getOwner(), "Order delivered", "Order " + o.getCode(), o.getId());
        }
        return orderService.toView(o, driver);
    }

    private Order own(User driver, Long orderId) {
        Order o = orderService.find(orderId);
        if (o.getDriver() == null || !o.getDriver().getId().equals(driver.getId())) {
            throw ApiException.forbidden("This is not your job");
        }
        return o;
    }

    public List<Views.OrderView> history(User driver) {
        return orders.findByDriverOrderByCreatedAtDesc(driver).stream().map(o -> orderService.toView(o, driver)).toList();
    }

    /** Data for the earnings screen and graph. */
    public Views.Earnings earnings(User driver, EarningsCalculator.Period period) {
        ZoneId zone = ZoneId.of(props.timezone());
        LocalDate today = LocalDate.now(zone);
        List<EarningsCalculator.Entry> entries = new ArrayList<>();
        BigDecimal todayTotal = BigDecimal.ZERO, weekTotal = BigDecimal.ZERO, all = BigDecimal.ZERO;
        int weekJobs = 0;
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        for (Order o : orders.findByDriverAndStatus(driver, OrderStatus.DELIVERED)) {
            if (o.getDeliveredAt() == null) continue;
            LocalDate d = o.getDeliveredAt().atZone(zone).toLocalDate();
            entries.add(new EarningsCalculator.Entry(d, o.getDeliveryFee()));
            all = all.add(o.getDeliveryFee());
            if (d.equals(today)) todayTotal = todayTotal.add(o.getDeliveryFee());
            if (!d.isBefore(weekStart)) {
                weekTotal = weekTotal.add(o.getDeliveryFee());
                weekJobs++;
            }
        }
        List<Views.EarningsBar> bars = EarningsCalculator.buckets(period, entries, today).stream()
                .map(b -> new Views.EarningsBar(b.label(), b.start(), b.amount())).toList();
        LocalDate nextSunday = today.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));
        List<Views.PayoutView> myPayouts = payouts.findByPayeeOrderByPeriodStartDesc(driver).stream()
                .map(Views.PayoutView::of).toList();
        return new Views.Earnings(period.name(), bars, all, todayTotal, weekTotal, weekJobs, nextSunday, myPayouts);
    }
}
