package zm.kalulu.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Weekly payment to a driver or restaurant (every Sunday). */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"payee_id", "period_start"}))
public class Payout {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "payee_id")
    private User payee;

    @Enumerated(EnumType.STRING)
    private PayeeType payeeType;

    @Column(name = "period_start")
    private LocalDate periodStart; // Sunday
    private LocalDate periodEnd;   // Saturday

    private int jobs;
    @Column(precision = 12, scale = 2) private BigDecimal gross;
    @Column(precision = 12, scale = 2) private BigDecimal cashCollected;
    @Column(precision = 12, scale = 2) private BigDecimal net;

    @Enumerated(EnumType.STRING)
    private PayoutStatus status = PayoutStatus.PENDING;

    private String reference;
    private String note;
    private Instant paidAt;
    private Instant createdAt = Instant.now();

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getPayee() { return payee; }
    public void setPayee(User payee) { this.payee = payee; }

    public PayeeType getPayeeType() { return payeeType; }
    public void setPayeeType(PayeeType payeeType) { this.payeeType = payeeType; }

    public LocalDate getPeriodStart() { return periodStart; }
    public void setPeriodStart(LocalDate periodStart) { this.periodStart = periodStart; }

    public LocalDate getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(LocalDate periodEnd) { this.periodEnd = periodEnd; }

    public int getJobs() { return jobs; }
    public void setJobs(int jobs) { this.jobs = jobs; }

    public PayoutStatus getStatus() { return status; }
    public void setStatus(PayoutStatus status) { this.status = status; }

    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public BigDecimal getGross() { return gross; }
    public void setGross(BigDecimal gross) { this.gross = gross; }

    public BigDecimal getCashCollected() { return cashCollected; }
    public void setCashCollected(BigDecimal cashCollected) { this.cashCollected = cashCollected; }

    public BigDecimal getNet() { return net; }
    public void setNet(BigDecimal net) { this.net = net; }
}
