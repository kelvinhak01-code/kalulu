package zm.kalulu.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.DeviceToken;
import zm.kalulu.domain.User;
import zm.kalulu.repo.DeviceTokenRepository;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.*;

/**
 * Phone push notifications through Firebase Cloud Messaging (HTTP v1 API).
 * Turned on by setting FIREBASE_PROJECT_ID and FIREBASE_CREDENTIALS (the service account JSON, or it in base64).
 * Without them every notification is still saved and shown in the app; only the phone push is skipped.
 */
@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    /** Published by NotificationService; sent after the database change is saved. */
    public record PushRequested(Long userId, String title, String body, Long orderId) {}

    private final KaluluProperties.Firebase cfg;
    private final DeviceTokenRepository devices;
    private final ObjectMapper json;
    private final RestClient http;

    private String clientEmail;
    private PrivateKey privateKey;
    private String tokenUri;
    private String accessToken;
    private Instant accessTokenExpires = Instant.EPOCH;

    public PushService(KaluluProperties props, DeviceTokenRepository devices, ObjectMapper json) {
        this.cfg = props.firebase() == null ? new KaluluProperties.Firebase(null, null) : props.firebase();
        this.devices = devices;
        this.json = json;
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(10_000);
        timeouts.setReadTimeout(20_000);
        this.http = RestClient.builder().requestFactory(timeouts).build();
        if (cfg.enabled()) {
            try {
                loadCredentials(cfg.credentials());
                log.info("Push notifications are ON (Firebase project {})", cfg.projectId());
            } catch (Exception e) {
                log.error("FIREBASE_CREDENTIALS could not be read, push notifications are OFF: {}", e.getMessage());
                privateKey = null;
            }
        } else {
            log.info("Push notifications are off (set FIREBASE_PROJECT_ID and FIREBASE_CREDENTIALS to turn on)");
        }
    }

    public boolean enabled() { return privateKey != null; }

    // ------------------------------------------------------------------ devices

    @Transactional
    public void register(User user, String token, String platform) {
        DeviceToken d = devices.findByToken(token).orElseGet(DeviceToken::new);
        d.setUser(user); // a phone belongs to whoever logged in last
        d.setToken(token);
        d.setPlatform(platform);
        d.setUpdatedAt(Instant.now());
        devices.save(d);
    }

    @Transactional
    public void unregister(String token) {
        devices.deleteByToken(token);
    }

    // ------------------------------------------------------------------ sending

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPush(PushRequested p) {
        if (!enabled()) return;
        for (DeviceToken d : devices.findByUserId(p.userId())) {
            try {
                send(d.getToken(), p);
            } catch (RestClientResponseException e) {
                String body = e.getResponseBodyAsString();
                if (e.getStatusCode().value() == 404 || body.contains("UNREGISTERED")
                        || (e.getStatusCode().value() == 400 && body.contains("registration token"))) {
                    devices.deleteByToken(d.getToken()); // app was uninstalled or token expired
                } else {
                    log.warn("Push to user {} failed: {} {}", p.userId(), e.getStatusCode(), body);
                }
            } catch (Exception e) {
                log.warn("Push to user {} failed: {}", p.userId(), e.getMessage());
            }
        }
    }

    private void send(String token, PushRequested p) {
        Map<String, Object> notification = new LinkedHashMap<>();
        notification.put("title", p.title());
        notification.put("body", p.body() == null ? "" : p.body());
        Map<String, String> data = new HashMap<>();
        if (p.orderId() != null) data.put("orderId", String.valueOf(p.orderId()));
        Map<String, Object> message = Map.of("message", Map.of(
                "token", token,
                "notification", notification,
                "data", data,
                "android", Map.of("priority", "high"),
                "apns", Map.of("payload", Map.of("aps", Map.of("sound", "default")))));
        http.post()
                .uri("https://fcm.googleapis.com/v1/projects/{p}/messages:send", cfg.projectId())
                .header("Authorization", "Bearer " + accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .body(message)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new RestClientResponseException("FCM error", res.getStatusCode(), res.getStatusText(),
                            res.getHeaders(), res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                })
                .toBodilessEntity();
    }

    // ------------------------------------------------------------------ Google sign-in (service account)

    private void loadCredentials(String raw) throws Exception {
        String text = raw.trim();
        if (!text.startsWith("{")) text = new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
        JsonNode sa = json.readTree(text);
        clientEmail = sa.path("client_email").asText();
        tokenUri = sa.path("token_uri").asText("https://oauth2.googleapis.com/token");
        String pem = sa.path("private_key").asText()
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    }

    /** OAuth access token for FCM, renewed 5 minutes before it expires. */
    private synchronized String accessToken() {
        if (accessToken != null && Instant.now().isBefore(accessTokenExpires.minusSeconds(300))) return accessToken;
        Instant now = Instant.now();
        String assertion = Jwts.builder()
                .issuer(clientEmail)
                .audience().add(tokenUri).and()
                .claim("scope", SCOPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
        form.add("assertion", assertion);
        JsonNode res = http.post().uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        accessToken = res.path("access_token").asText();
        accessTokenExpires = now.plusSeconds(res.path("expires_in").asLong(3600));
        return accessToken;
    }
}
