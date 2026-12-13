package zm.kalulu.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * An uploaded photo, kept in the database (bytea on PostgreSQL).
 * The app shrinks photos before uploading, so each is usually 100-300 KB.
 */
@Entity
@Table(indexes = @Index(columnList = "fileKey", unique = true))
public class StoredFile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Random, unguessable id used in links: /api/public/files/{fileKey} or /api/files/{fileKey} */
    @Column(nullable = false, unique = true, length = 40)
    private String fileKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FileKind kind;

    @ManyToOne(optional = false)
    private User owner;

    /** For delivery photos: the order they prove. */
    private Long orderId;

    private String contentType;

    private int size;

    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(length = 5_000_000, nullable = false)
    private byte[] data;

    private Instant createdAt = Instant.now();

    // ----- getters and setters -----

    public Long getId() { return id; }
    public String getFileKey() { return fileKey; }
    public void setFileKey(String fileKey) { this.fileKey = fileKey; }
    public FileKind getKind() { return kind; }
    public void setKind(FileKind kind) { this.kind = kind; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public int getSize() { return size; }
    public void setSize(int size) { this.size = size; }
    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }
    public Instant getCreatedAt() { return createdAt; }
}
