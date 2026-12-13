package zm.kalulu.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** One star rating (1-5) for one order. Each person can rate each side of an order once. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "rater_id", "target"}))
public class Rating {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(optional = false)
    @JoinColumn(name = "rater_id")
    private User rater;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RatingTarget target;

    private int stars;

    @Column(length = 500)
    private String comment;

    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }
    public User getRater() { return rater; }
    public void setRater(User rater) { this.rater = rater; }
    public RatingTarget getTarget() { return target; }
    public void setTarget(RatingTarget target) { this.target = target; }
    public int getStars() { return stars; }
    public void setStars(int stars) { this.stars = stars; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Instant getCreatedAt() { return createdAt; }
}
