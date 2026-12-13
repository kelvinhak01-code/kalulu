package zm.kalulu.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Every job in Kalulu is an Order: food, pickups, parcels, city-to-city, bulk and rides. */
@Entity
@Table(name = "orders")
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stops two drivers from accepting the same job at the same moment. */
    @Version
    private Long version;

    /** Short code shown to customers, e.g. KAL-4F7Q2 */
    @Column(unique = true)
    private String code;

    @ManyToOne(optional = false)
    private User customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ServiceType serviceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @ManyToOne
    private Restaurant restaurant;

    @ManyToOne
    private User driver;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_id")
    private List<OrderItem> items = new ArrayList<>();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "pickup_label")),
            @AttributeOverride(name = "address", column = @Column(name = "pickup_address")),
            @AttributeOverride(name = "lat", column = @Column(name = "pickup_lat")),
            @AttributeOverride(name = "lng", column = @Column(name = "pickup_lng"))
    })
    private Place pickup;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "label", column = @Column(name = "dropoff_label")),
            @AttributeOverride(name = "address", column = @Column(name = "dropoff_address")),
            @AttributeOverride(name = "lat", column = @Column(name = "dropoff_lat")),
            @AttributeOverride(name = "lng", column = @Column(name = "dropoff_lng"))
    })
    private Place dropoff;

    /** Extra stops for rides (in order, between pickup and drop-off). */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_stops", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "stop_index")
    private List<Place> stops = new ArrayList<>();

    private String fromCity;
    private String toCity;

    private Double weightKg;
    private String itemDescription;

    /** Who receives a parcel / city-to-city delivery */
    private String recipientName;
    private String recipientPhone;

    @Enumerated(EnumType.STRING)
    private VehicleType vehicleType;

    private Double distanceKm;

    @Column(precision = 12, scale = 2) private BigDecimal itemsTotal = BigDecimal.ZERO;
    /** Trip fare: goes 100% to the driver. */
    @Column(precision = 12, scale = 2) private BigDecimal deliveryFee = BigDecimal.ZERO;
    /** Kalulu's flat service fee. */
    @Column(precision = 12, scale = 2) private BigDecimal serviceFee = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2) private BigDecimal total = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Column(length = 1000)
    private String notes;

    /** Live driver position for tracking */
    private Double driverLat;
    private Double driverLng;
    private Instant driverLocationAt;

    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();
    private Instant deliveredAt;

    /** Proof of delivery: 4-digit PIN the customer gives the driver at drop-off. Not used for rides or pickups. */
    @Column(length = 4)
    private String deliveryPin;
    /** Wrong PIN tries; after 5 the driver must take a photo instead. Nullable for existing rows. */
    private Integer pinAttempts;
    /** PIN or PHOTO: how the driver proved the delivery. */
    private String proofMethod;
    /** Key of the DELIVERY_PROOF photo, if the driver took one. */
    private String proofPhotoKey;

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public User getCustomer() { return customer; }
    public void setCustomer(User customer) { this.customer = customer; }

    public ServiceType getServiceType() { return serviceType; }
    public void setServiceType(ServiceType serviceType) { this.serviceType = serviceType; }

    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }

    public Restaurant getRestaurant() { return restaurant; }
    public void setRestaurant(Restaurant restaurant) { this.restaurant = restaurant; }

    public User getDriver() { return driver; }
    public void setDriver(User driver) { this.driver = driver; }

    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }

    public Place getPickup() { return pickup; }
    public void setPickup(Place pickup) { this.pickup = pickup; }

    public Place getDropoff() { return dropoff; }
    public void setDropoff(Place dropoff) { this.dropoff = dropoff; }

    public List<Place> getStops() { return stops; }
    public void setStops(List<Place> stops) { this.stops = stops; }

    public String getFromCity() { return fromCity; }
    public void setFromCity(String fromCity) { this.fromCity = fromCity; }

    public String getToCity() { return toCity; }
    public void setToCity(String toCity) { this.toCity = toCity; }

    public Double getWeightKg() { return weightKg; }
    public void setWeightKg(Double weightKg) { this.weightKg = weightKg; }

    public String getItemDescription() { return itemDescription; }
    public void setItemDescription(String itemDescription) { this.itemDescription = itemDescription; }

    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }

    public String getRecipientPhone() { return recipientPhone; }
    public void setRecipientPhone(String recipientPhone) { this.recipientPhone = recipientPhone; }

    public VehicleType getVehicleType() { return vehicleType; }
    public void setVehicleType(VehicleType vehicleType) { this.vehicleType = vehicleType; }

    public Double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(Double distanceKm) { this.distanceKm = distanceKm; }

    public BigDecimal getItemsTotal() { return itemsTotal; }
    public void setItemsTotal(BigDecimal itemsTotal) { this.itemsTotal = itemsTotal; }

    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public void setDeliveryFee(BigDecimal deliveryFee) { this.deliveryFee = deliveryFee; }

    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }

    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Double getDriverLat() { return driverLat; }
    public void setDriverLat(Double driverLat) { this.driverLat = driverLat; }

    public Double getDriverLng() { return driverLng; }
    public void setDriverLng(Double driverLng) { this.driverLng = driverLng; }

    public Instant getDriverLocationAt() { return driverLocationAt; }
    public void setDriverLocationAt(Instant driverLocationAt) { this.driverLocationAt = driverLocationAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }

    public BigDecimal getServiceFee() { return serviceFee; }
    public void setServiceFee(BigDecimal serviceFee) { this.serviceFee = serviceFee; }

    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }

    public String getDeliveryPin() { return deliveryPin; }
    public void setDeliveryPin(String deliveryPin) { this.deliveryPin = deliveryPin; }
    public int getPinAttempts() { return pinAttempts == null ? 0 : pinAttempts; }
    public void setPinAttempts(int pinAttempts) { this.pinAttempts = pinAttempts; }
    public String getProofMethod() { return proofMethod; }
    public void setProofMethod(String proofMethod) { this.proofMethod = proofMethod; }
    public String getProofPhotoKey() { return proofPhotoKey; }
    public void setProofPhotoKey(String proofPhotoKey) { this.proofPhotoKey = proofPhotoKey; }

    /** Deliveries need a PIN or photo at drop-off. Rides (passenger is there) and restaurant pickups don't. */
    public boolean needsProofOfDelivery() {
        return serviceType != ServiceType.RIDE && serviceType != ServiceType.PICKUP;
    }
}
