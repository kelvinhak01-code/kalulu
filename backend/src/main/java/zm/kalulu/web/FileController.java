package zm.kalulu.web;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import zm.kalulu.domain.FileKind;
import zm.kalulu.domain.StoredFile;
import zm.kalulu.domain.User;
import zm.kalulu.service.FileService;

import java.time.Duration;
import java.util.Map;

/** Upload a photo, then send its key/url with the menu item, driver details or delivery. */
@RestController
public class FileController {
    private final FileService files;

    public FileController(FileService files) {
        this.files = files;
    }

    /** kind = MENU, RESTAURANT, DRIVER_DOC or DELIVERY_PROOF. Form field name: "file". */
    @PostMapping(value = "/api/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> upload(@AuthenticationPrincipal User user, @RequestParam FileKind kind,
                                      @RequestParam("file") MultipartFile file) {
        StoredFile f = files.upload(user, kind, file);
        String url = kind.isPublic ? FileService.publicPath(f.getFileKey()) : FileService.privatePath(f.getFileKey());
        return Map.of("key", f.getFileKey(), "url", url);
    }

    @GetMapping("/api/public/files/{key}")
    public ResponseEntity<byte[]> publicFile(@PathVariable String key) {
        StoredFile f = files.getPublic(key);
        return serve(f, CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

    @GetMapping("/api/files/{key}")
    public ResponseEntity<byte[]> privateFile(@AuthenticationPrincipal User user, @PathVariable String key) {
        return serve(files.getPrivate(user, key), CacheControl.noStore().cachePrivate());
    }

    private static ResponseEntity<byte[]> serve(StoredFile f, CacheControl cache) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.getContentType()))
                .cacheControl(cache)
                .header("X-Content-Type-Options", "nosniff")
                .body(f.getData());
    }
}
