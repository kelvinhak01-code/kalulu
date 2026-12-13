package zm.kalulu.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
public class Restaurant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private User owner;

    @Column(nullable = false)
    private String name;

    @Column(length = 1000)
    private String description;

    private String address;
    private Double lat;
    private Double lng;
    private String city;
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    private PlanTier plan = PlanTier.FREE;

    /** Paid plans stay active until this date, then fall back to FREE. */
    private LocalDate planPaidUntil;

    /** Restaurant asked Kalulu staff about the PRO plan. */
    private boolean proRequested;

    /** Kalulu admin must approve a restaurant before customers can see it. */
    private boolean approved;

    /** Owner can close the restaurant for the day. */
    private boolean open = true;

    private boolean offersDelivery = true;
    private boolean offersPickup = true;

    /** Mobile money number for weekly payouts. */
    private String payoutNumber;
    private String payoutNetwork;

    private Instant createdAt = Instant.now();

    /** Star ratings received (1-5). Nullable so existing rows upgrade cleanly. */
    private Long ratingTotal;
    private Integer ratingCount;

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }

    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public PlanTier getPlan() { return plan; }
    public void setPlan(PlanTier plan) { this.plan = plan; }

    public LocalDate getPlanPaidUntil() { return planPaidUntil; }
    public void setPlanPaidUntil(LocalDate planPaidUntil) { this.planPaidUntil = planPaidUntil; }

    public boolean isProRequested() { return proRequested; }
    public void setProRequested(boolean proRequested) { this.proRequested = proRequested; }

    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }

    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }

    public boolean isOffersDelivery() { return offersDelivery; }
    public void setOffersDelivery(boolean offersDelivery) { this.offersDelivery = offersDelivery; }

    public boolean isOffersPickup() { return offersPickup; }
    public void setOffersPickup(boolean offersPickup) { this.offersPickup = offersPickup; }

    public String getPayoutNumber() { return payoutNumber; }
    public void setPayoutNumber(String payoutNumber) { this.payoutNumber = payoutNumber; }

    public String getPayoutNetwork() { return payoutNetwork; }
    public void setPayoutNetwork(String payoutNetwork) { this.payoutNetwork = payoutNetwork; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public int getRatingCount() { return ratingCount == null ? 0 : ratingCount; }

    /** Average stars rounded to one decimal, or null when nobody has rated yet. */
    public Double averageRating() {
        int n = getRatingCount();
        return n == 0 ? null : Math.round((ratingTotal == null ? 0 : ratingTotal) * 10.0 / n) / 10.0;
    }

    public void addRating(int stars) {
        ratingTotal = (ratingTotal == null ? 0 : ratingTotal) + stars;
        ratingCount = getRatingCount() + 1;
    }
}
