package zm.kalulu.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    /** Phone number is used to log in, e.g. 0971234567 */
    @Column(nullable = false, unique = true)
    private String phone;

    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private String city;

    private boolean active = true;

    private Instant createdAt = Instant.now();

    /** Star ratings received (1-5). Nullable so existing rows upgrade cleanly. */
    private Long ratingTotal;
    private Integer ratingCount;

    // ----- getters and setters -----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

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
