package zm.kalulu.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import zm.kalulu.domain.*;

import java.math.BigDecimal;
import java.util.List;

/** Data the app sends to the server. */
public final class Requests {
    private Requests() {}

    public record Register(
            @NotBlank String fullName,
            @NotBlank @Pattern(regexp = "^\\+?[0-9]{9,13}$", message = "must be a valid phone number") String phone,
            @Email String email,
            @NotBlank @Size(min = 6, message = "must be at least 6 characters") String password,
            @NotNull Role role,
            String city) {}

    public record Login(@NotBlank String phone, @NotBlank String password) {}

    public record PlaceIn(String label, String address, @NotNull Double lat, @NotNull Double lng) {}

    public record CartItem(@NotNull Long menuItemId, @Min(1) int quantity) {}

    /** One request type for every service. Which fields are needed depends on serviceType. */
    public record CreateOrder(
            @NotNull ServiceType serviceType,
            Long restaurantId,              // FOOD_DELIVERY, PICKUP
            @Valid List<CartItem> items,    // FOOD_DELIVERY, PICKUP
            @Valid PlaceIn pickup,          // all except food (restaurant is the pickup)
            @Valid PlaceIn dropoff,         // all except PICKUP
            @Valid List<PlaceIn> stops,     // RIDE extra stops
            String fromCity, String toCity, // CITY_TO_CITY
            Double weightKg,                // PARCEL, CITY_TO_CITY, BULK
            String itemDescription,
            String recipientName, String recipientPhone,
            @NotNull PaymentMethod paymentMethod,
            String notes) {}

    public record RestaurantIn(
            @NotBlank String name, String description, String address,
            Double lat, Double lng, String city, String imageUrl,
            Boolean offersDelivery, Boolean offersPickup,
            String payoutNumber, String payoutNetwork) {}

    public record MenuItemIn(
            @NotBlank String name, String description, String category,
            @NotNull @DecimalMin("0.0") BigDecimal price, String imageUrl, Boolean available) {}

    public record ChoosePlan(@NotNull PlanTier plan) {}

    public record DriverProfileIn(
            @NotNull VehicleType vehicleType,
            String plateNumber,
            @NotBlank String licenceNumber,
            @NotBlank String nrcNumber,
            @NotBlank String policeClearanceNumber,
            @AssertTrue(message = "you must agree to the background check") boolean consentToBackgroundCheck,
            String city,
            @NotBlank String mobileMoneyNumber,
            @NotBlank String mobileMoneyNetwork,
            // Keys from POST /api/files?kind=DRIVER_DOC
            String licencePhotoKey,
            String nrcPhotoKey,
            String policeClearancePhotoKey) {}

    public record Location(@NotNull Double lat, @NotNull Double lng) {}

    public record Online(boolean online, Double lat, Double lng) {}

    public record ReviewDriver(@NotNull CheckStatus decision, List<Offence> flaggedOffences, String notes) {}

    public record SetPlan(@NotNull PlanTier plan, Integer months) {}

    public record MarkPaid(String reference, String note) {}

    /** Proof of delivery: the customer's PIN, or the key of a DELIVERY_PROOF photo. */
    public record Delivered(String pin, String photoKey) {}

    public record Rate(@NotNull RatingTarget target, @Min(1) @Max(5) int stars, @Size(max = 500) String comment) {}

    public record Sos(Double lat, Double lng) {}

    public record ResolveSos(@Size(max = 1000) String note) {}

    /** Firebase Cloud Messaging token of this phone. */
    public record Device(@NotBlank @Size(max = 4096) String token, String platform) {}
}
