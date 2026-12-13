package zm.kalulu.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.*;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.StoredFileRepository;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/** Photo uploads: menu and restaurant pictures, driver documents and proof-of-delivery photos. */
@Service
public class FileService {
    public static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final int MAX_UPLOADS_PER_DAY = 200;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StoredFileRepository files;
    private final OrderRepository orders;

    public FileService(StoredFileRepository files, OrderRepository orders) {
        this.files = files;
        this.orders = orders;
    }

    @Transactional
    public StoredFile upload(User user, FileKind kind, MultipartFile upload) {
        switch (kind) {
            case MENU, RESTAURANT -> requireRole(user, Role.RESTAURANT);
            case DRIVER_DOC, DELIVERY_PROOF -> requireRole(user, Role.DRIVER);
        }
        if (upload == null || upload.isEmpty()) throw ApiException.bad("Choose a photo");
        if (upload.getSize() > MAX_BYTES) throw ApiException.bad("Photo is too big (max 3 MB)");
        if (files.countByOwnerAndCreatedAtAfter(user, Instant.now().minus(Duration.ofDays(1))) >= MAX_UPLOADS_PER_DAY) {
            throw ApiException.bad("Too many uploads today. Try again tomorrow.");
        }
        byte[] data;
        try {
            data = upload.getBytes();
        } catch (IOException e) {
            throw ApiException.bad("Could not read the photo");
        }
        String type = imageType(data);
        if (type == null) throw ApiException.bad("Only JPEG, PNG or WebP photos are allowed");

        StoredFile f = new StoredFile();
        f.setFileKey(newKey());
        f.setKind(kind);
        f.setOwner(user);
        f.setContentType(type);
        f.setSize(data.length);
        f.setData(data);
        return files.save(f);
    }

    public StoredFile getPublic(String key) {
        StoredFile f = files.findByFileKey(key).orElseThrow(() -> ApiException.notFound("Photo not found"));
        if (!f.getKind().isPublic) throw ApiException.notFound("Photo not found");
        return f;
    }

    /** Private photos: the uploader, admins, and for delivery photos the order's customer. */
    public StoredFile getPrivate(User user, String key) {
        StoredFile f = files.findByFileKey(key).orElseThrow(() -> ApiException.notFound("Photo not found"));
        if (f.getKind().isPublic || canView(user, f)) return f;
        throw ApiException.notFound("Photo not found"); // don't reveal that it exists
    }

    private boolean canView(User user, StoredFile f) {
        if (user.getRole() == Role.ADMIN || f.getOwner().getId().equals(user.getId())) return true;
        if (f.getKind() == FileKind.DELIVERY_PROOF && f.getOrderId() != null) {
            return orders.findById(f.getOrderId())
                    .map(o -> o.getCustomer().getId().equals(user.getId()))
                    .orElse(false);
        }
        return false;
    }

    /** Checks that a key the app sent belongs to this user and is the right kind of photo. */
    public StoredFile requireOwn(User user, String key, FileKind kind) {
        StoredFile f = files.findByFileKey(key).orElse(null);
        if (f == null || f.getKind() != kind || !f.getOwner().getId().equals(user.getId())) {
            throw ApiException.bad("Photo not found. Please upload it again.");
        }
        return f;
    }

    @Transactional
    public void attachToOrder(StoredFile f, Long orderId) {
        f.setOrderId(orderId);
        files.save(f);
    }

    public static String publicPath(String key) { return "/api/public/files/" + key; }

    public static String privatePath(String key) { return key == null ? null : "/api/files/" + key; }

    private static void requireRole(User user, Role role) {
        if (user.getRole() != role) throw ApiException.forbidden("You can't upload this kind of photo");
    }

    /** Looks at the first bytes of the file instead of trusting the name or browser. */
    static String imageType(byte[] d) {
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d.length > 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "image/webp";
        return null;
    }

    private static String newKey() {
        byte[] b = new byte[16];
        RANDOM.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }
}
