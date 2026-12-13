package zm.kalulu.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Settings from the "kalulu:" section of application.yml */
@ConfigurationProperties(prefix = "kalulu")
public record KaluluProperties(
        String timezone,
        String publicBaseUrl,
        boolean seedDemo,
        Jwt jwt,
        Admin admin,
        Pricing pricing,
        Flutterwave flutterwave,
        List<String> cities,
        String emergencyNumber,
        Firebase firebase
) {
    /** Push notifications. Empty credentials = push is off (the app still checks for notifications). */
    public record Firebase(String projectId, String credentials) {
        public boolean enabled() {
            return projectId != null && !projectId.isBlank() && credentials != null && !credentials.isBlank();
        }
    }

    public record Jwt(String secret, int validDays) {}

    public record Admin(String phone, String password, String name) {}

    public record Pricing(BigDecimal serviceFee, double bikeMaxKg, double carMaxKg,
                          double jobRadiusKm, int planDays) {}

    public record Flutterwave(String secretKey, String webhookHash, String baseUrl, String currency,
                              boolean transfersEnabled, Map<String, String> mobileMoneyBankCodes) {
        /** No secret key = dev mode (payments are simulated). */
        public boolean devMode() { return secretKey == null || secretKey.isBlank(); }
    }
}
