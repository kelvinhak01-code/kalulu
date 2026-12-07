package zm.kalulu.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.User;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/** Creates and reads login tokens. The app sends the token with every request. */
@Service
public class JwtService {
    private final SecretKey key;
    private final int validDays;

    public JwtService(KaluluProperties props) {
        this.key = Keys.hmacShaKeyFor(props.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.validDays = props.jwt().validDays();
    }

    public String createToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(validDays, ChronoUnit.DAYS)))
                .signWith(key)
                .compact();
    }

    /** Returns the user id inside the token, or null if the token is invalid or expired. */
    public Long readUserId(String token) {
        try {
            String sub = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token).getPayload().getSubject();
            return Long.valueOf(sub);
        } catch (Exception e) {
            return null;
        }
    }
}
