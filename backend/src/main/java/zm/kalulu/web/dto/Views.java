package zm.kalulu.web.dto;

import zm.kalulu.domain.*;
import zm.kalulu.service.FileService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Data the server sends back to the app. We never send database objects directly (e.g. passwords). */
public final class Views {
    private Views() {}

    public record UserView(Long id, String fullName, String phone, String email, Role role, String city) {
        public static UserView of(User u) {
            return new UserView(u.getId(), u.getFullName(), u.getPhone(), u.getEmail(), u.getRole(), u.getCity());
        }
    }

    public record AuthResponse(String token, UserView user) {}

    public record PlaceView(String label, String address, Double lat, Double lng) {
        public static PlaceView of(Place p) {
            return p == null ? null : new PlaceView(p.getLabel(), p.getAddress(), p.getLat(), p.getLng());
        }
    }

    public record PlanView(PlanTier tier, int price, Integer slots, boolean unlimited, boolean customPrice,
                           List<String> features) {
        public static PlanView of(PlanTier t) {
            return new PlanView(t, t.price, t.unlimited() ? null : t.slots, t.unlimited(), t.customPrice, t.features);
        }
    }

    public record RestaurantView(Long id, String name, String description, String address, Double lat, Double lng,
                                 String city, String imageUrl, boolean open, boolean offersDelivery,
                                 boolean offersPickup, PlanTier plan, LocalDate planPaidUntil, boolean approved,
                                 boolean proRequested, String ownerName, String ownerPhone,
                                 Double rating, int ratingCount) {
        public static RestaurantView of(Restaurant r) {
            return new RestaurantView(r.getId(), r.getName(), r.getDescription(), r.getAddress(), r.getLat(),
                    r.getLng(), r.getCity(), r.getImageUrl(), r.isOpen(), r.isOffersDelivery(), r.isOffersPickup(),
                    r.getPlan(), r.getPlanPaidUntil(), r.isApproved(), r.isProRequested(),
                    r.getOwner().getFullName(), r.getOwner().getPhone(), r.averageRating(), r.getRatingCount());
        }
    }

    public record MenuItemView(Long id, String name, String description, String category, BigDecimal price,
                               String imageUrl, boolean available) {
        public static MenuItemView of(MenuItem m) {
            return new MenuItemView(m.getId(), m.getName(), m.getDescription(), m.getCategory(), m.getPrice(),
                    m.getImageUrl(), m.isAvailable());
        }
    }

    public record OrderItemView(String name, BigDecimal unitPrice, int quantity) {}

    public record DriverInfo(String name, String phone, VehicleType vehicleType, String plateNumber, Double rating,
                             int ratingCount) {}

    public record OrderView(Long id, String code, ServiceType serviceType, OrderStatus status,
                            Long restaurantId, String restaurantName, String customerName, String customerPhone,
                            List<OrderItemView> items, PlaceView pickup, PlaceView dropoff, List<PlaceView> stops,
                            String fromCity, String toCity, Double weightKg, String itemDescription,
                            String recipientName, String recipientPhone, VehicleType vehicleType, Double distanceKm,
                            BigDecimal itemsTotal, BigDecimal deliveryFee, BigDecimal serviceFee, BigDecimal total,
                            PaymentMethod paymentMethod, PaymentStatus paymentStatus, String notes,
                            DriverInfo driver, Double driverLat, Double driverLng, Instant driverLocationAt,
                            Instant createdAt, Instant deliveredAt,
                            // Proof of delivery. deliveryPin is only sent to the customer who placed the order.
                            boolean needsProof, String deliveryPin, String proofMethod, String proofPhotoUrl,
                            // Ratings: the customer's average (for drivers/restaurants), and what the viewer can still rate
                            Double customerRating, List<RatingTarget> canRate) {}

    public record CreateOrderResponse(OrderView order, String paymentLink, String txRef) {}

    public record Quote(ServiceType serviceType, VehicleType vehicleType, Double distanceKm, BigDecimal itemsTotal,
                        BigDecimal deliveryFee, BigDecimal serviceFee, BigDecimal total) {}

    public record DriverProfileView(Long id, Long userId, String name, String phone, VehicleType vehicleType,
                                    String plateNumber, String licenceNumber, String nrcNumber,
                                    String policeClearanceNumber, boolean consentToBackgroundCheck,
                                    CheckStatus checkStatus, String checkNotes, String flaggedOffences,
                                    String city, String mobileMoneyNumber, String mobileMoneyNetwork,
                                    boolean online, Double lat, Double lng,
                                    String licencePhotoUrl, String nrcPhotoUrl, String policeClearancePhotoUrl,
                                    Double rating, int ratingCount) {
        public static DriverProfileView of(DriverProfile d) {
            return new DriverProfileView(d.getId(), d.getUser().getId(), d.getUser().getFullName(),
                    d.getUser().getPhone(), d.getVehicleType(), d.getPlateNumber(), d.getLicenceNumber(),
                    d.getNrcNumber(), d.getPoliceClearanceNumber(), d.isConsentToBackgroundCheck(),
                    d.getCheckStatus(), d.getCheckNotes(), d.getFlaggedOffences(), d.getCity(),
                    d.getMobileMoneyNumber(), d.getMobileMoneyNetwork(), d.isOnline(), d.getLat(), d.getLng(),
                    FileService.privatePath(d.getLicencePhotoKey()), FileService.privatePath(d.getNrcPhotoKey()),
                    FileService.privatePath(d.getPoliceClearancePhotoKey()),
                    d.getUser().averageRating(), d.getUser().getRatingCount());
        }
    }

    public record JobView(OrderView order, double kmToPickup) {}

    public record SavedLocationView(Long id, String label, String address, Double lat, Double lng) {
        public static SavedLocationView of(SavedLocation s) {
            return new SavedLocationView(s.getId(), s.getLabel(), s.getAddress(), s.getLat(), s.getLng());
        }
    }

    public record PayoutView(Long id, Long payeeId, String payeeName, String payeePhone, PayeeType payeeType,
                             LocalDate periodStart, LocalDate periodEnd, int jobs, BigDecimal gross,
                             BigDecimal cashCollected, BigDecimal net, PayoutStatus status, String reference,
                             Instant paidAt) {
        public static PayoutView of(Payout p) {
            return new PayoutView(p.getId(), p.getPayee().getId(), p.getPayee().getFullName(),
                    p.getPayee().getPhone(), p.getPayeeType(), p.getPeriodStart(), p.getPeriodEnd(), p.getJobs(),
                    p.getGross(), p.getCashCollected(), p.getNet(), p.getStatus(), p.getReference(), p.getPaidAt());
        }
    }

    public record NotificationView(Long id, String title, String body, Long orderId, boolean seen, Instant createdAt) {
        public static NotificationView of(Notification n) {
            return new NotificationView(n.getId(), n.getTitle(), n.getBody(), n.getOrderId(), n.isSeen(),
                    n.getCreatedAt());
        }
    }

    public record EarningsBar(String label, LocalDate start, BigDecimal amount) {}

    public record Earnings(String period, List<EarningsBar> bars, BigDecimal total, BigDecimal today,
                           BigDecimal thisWeek, int jobsThisWeek, LocalDate nextPayoutDate,
                           List<PayoutView> payouts) {}

    public record CountByDay(LocalDate date, long count) {}

    public record TopItem(String name, long quantity) {}

    public record RestaurantDashboard(RestaurantView restaurant, long ordersToday, long ordersThisWeek,
                                      long ordersThisMonth, BigDecimal salesThisMonth, long activeOrders,
                                      int slotsUsed, Integer slotsMax, List<CountByDay> last7Days,
                                      List<TopItem> topItems) {}

    public record AdminOverview(long customers, long businesses, long restaurants, long drivers, long ordersToday,
                                long driversOnline, long pendingDriverChecks, long pendingRestaurants,
                                BigDecimal serviceFeesThisMonth, BigDecimal planIncomeThisMonth, long openSos,
                                long refundsWaiting) {}

    public record SosView(Long id, Long orderId, String orderCode, ServiceType serviceType, String raisedByName,
                          String raisedByPhone, Role raisedByRole, String customerName, String customerPhone,
                          String driverName, String driverPhone, Double lat, Double lng, Instant createdAt,
                          Instant updatedAt, Instant resolvedAt, String resolvedBy, String note) {
        public static SosView of(SosAlert a) {
            Order o = a.getOrder();
            User d = o.getDriver();
            return new SosView(a.getId(), o.getId(), o.getCode(), o.getServiceType(), a.getRaisedBy().getFullName(),
                    a.getRaisedBy().getPhone(), a.getRaisedBy().getRole(), o.getCustomer().getFullName(),
                    o.getCustomer().getPhone(), d == null ? null : d.getFullName(), d == null ? null : d.getPhone(),
                    a.getLat(), a.getLng(), a.getCreatedAt(), a.getUpdatedAt(), a.getResolvedAt(), a.getResolvedBy(),
                    a.getNote());
        }
    }
}
