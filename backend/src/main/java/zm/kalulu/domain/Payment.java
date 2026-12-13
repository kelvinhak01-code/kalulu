package zm.kalulu.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/** A payment through the Flutterwave gateway: either for an order or for a restaurant plan. */
@Entity
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Our unique reference sent to Flutterwave. */
    @Column(unique = true, nullable = false)
    private String txRef;

    @Enumerated(EnumType.STRING)
    private PaymentPurpose purpose;

    @ManyToOne private Order order;
    @ManyToOne private Restaurant restaurant;

    @Enumerated(EnumType.STRING)
    private PlanTier plan;

    @ManyToOne(optional = false)
    private User payer;

    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status = PaymentStatus.PENDING;

    private String providerTxId;

    @Column(length = 1000)
    private String checkoutLink;

    private Instant createdAt = Instant.now();
    private Instant paidAt;

    /** Flutterwave refund id, when the payment was refunded. */
    private String refundId;
    private Instant refundedAt;

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTxRef() { return txRef; }
    public void setTxRef(String txRef) { this.txRef = txRef; }

    public PaymentPurpose getPurpose() { return purpose; }
    public void setPurpose(PaymentPurpose purpose) { this.purpose = purpose; }

    public PlanTier getPlan() { return plan; }
    public void setPlan(PlanTier plan) { this.plan = plan; }

    public User getPayer() { return payer; }
    public void setPayer(User payer) { this.payer = payer; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }

    public String getProviderTxId() { return providerTxId; }
    public void setProviderTxId(String providerTxId) { this.providerTxId = providerTxId; }

    public String getCheckoutLink() { return checkoutLink; }
    public void setCheckoutLink(String checkoutLink) { this.checkoutLink = checkoutLink; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }

    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }

    public Restaurant getRestaurant() { return restaurant; }
    public void setRestaurant(Restaurant restaurant) { this.restaurant = restaurant; }

    public String getRefundId() { return refundId; }
    public void setRefundId(String refundId) { this.refundId = refundId; }
    public Instant getRefundedAt() { return refundedAt; }
    public void setRefundedAt(Instant refundedAt) { this.refundedAt = refundedAt; }
}
