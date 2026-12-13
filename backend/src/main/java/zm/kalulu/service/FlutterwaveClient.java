package zm.kalulu.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Talks to the Flutterwave payment gateway (https://developer.flutterwave.com).
 * Customers pay with Airtel Money, MTN MoMo, Zamtel Kwacha or card on Flutterwave's checkout page.
 */
@Component
public class FlutterwaveClient {
    private static final Logger log = LoggerFactory.getLogger(FlutterwaveClient.class);

    private final KaluluProperties.Flutterwave cfg;
    private final RestClient http;

    public FlutterwaveClient(KaluluProperties props) {
        this.cfg = props.flutterwave();
        var timeouts = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(10_000);
        timeouts.setReadTimeout(30_000);
        this.http = RestClient.builder()
                .requestFactory(timeouts)
                .baseUrl(cfg.baseUrl())
                .defaultHeader("Authorization", "Bearer " + (cfg.secretKey() == null ? "" : cfg.secretKey()))
                .build();
    }

    public boolean devMode() { return cfg.devMode(); }

    /** Creates a hosted checkout page and returns its link. */
    public String createCheckout(String txRef, BigDecimal amount, String name, String phone, String email,
                                 String redirectUrl, String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tx_ref", txRef);
        body.put("amount", amount);
        body.put("currency", cfg.currency());
        body.put("redirect_url", redirectUrl);
        body.put("payment_options", "mobilemoneyzambia,card");
        body.put("customer", Map.of(
                "name", name,
                "phonenumber", phone,
                "email", email != null && !email.isBlank() ? email : phone + "@customers.kalulu.app"));
        body.put("customizations", Map.of("title", title));

        JsonNode res = http.post().uri("/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (res == null || !"success".equals(res.path("status").asText())) {
            log.warn("Flutterwave checkout failed: {}", res);
            throw ApiException.bad("Could not start payment. Please try again.");
        }
        return res.path("data").path("link").asText();
    }

    public record Verification(boolean successful, BigDecimal amount, String currency, String providerTxId) {}

    /** Asks Flutterwave whether a payment really went through. Never trust the app or redirect alone. */
    public Verification verifyByReference(String txRef) {
        JsonNode res = http.get().uri(u -> u.path("/transactions/verify_by_reference").queryParam("tx_ref", txRef).build())
                .retrieve()
                .body(JsonNode.class);
        JsonNode data = res == null ? null : res.path("data");
        if (data == null || data.isMissingNode()) {
            return new Verification(false, BigDecimal.ZERO, null, null);
        }
        return new Verification(
                "successful".equalsIgnoreCase(data.path("status").asText()),
                new BigDecimal(data.path("amount").asText("0")),
                data.path("currency").asText(),
                data.path("id").asText());
    }

    /**
     * Full refund of a successful payment (Flutterwave transaction id). Returns the refund id.
     * https://developer.flutterwave.com/reference/endpoints/transactions#refund-a-transaction
     */
    public String refund(String transactionId, BigDecimal amount) {
        JsonNode res = http.post().uri("/transactions/{id}/refund", transactionId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amount))
                .retrieve()
                .body(JsonNode.class);
        if (res == null || !"success".equals(res.path("status").asText())) {
            log.warn("Flutterwave refund failed: {}", res);
            throw ApiException.bad("Refund failed: " + (res == null ? "no response" : res.path("message").asText()));
        }
        return res.path("data").path("id").asText();
    }

    public boolean webhookHashMatches(String hash) {
        return cfg.webhookHash() != null && !cfg.webhookHash().isBlank() && cfg.webhookHash().equals(hash);
    }

    public boolean transfersEnabled() { return cfg.transfersEnabled() && !cfg.devMode(); }

    /**
     * Sends a weekly payout to a mobile money number.
     * IMPORTANT: confirm the Zambian mobile money "account_bank" codes with Flutterwave before enabling.
     */
    public String transferToMobileMoney(String network, String number, BigDecimal amount, String reference,
                                        String beneficiaryName, String narration) {
        String bankCode = cfg.mobileMoneyBankCodes() == null ? null : cfg.mobileMoneyBankCodes().get(network);
        if (bankCode == null || bankCode.isBlank()) {
            throw ApiException.bad("No Flutterwave bank code configured for network " + network);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("account_bank", bankCode);
        body.put("account_number", number);
        body.put("amount", amount);
        body.put("currency", cfg.currency());
        body.put("narration", narration);
        body.put("reference", reference);
        body.put("beneficiary_name", beneficiaryName);
        JsonNode res = http.post().uri("/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (res == null || !"success".equals(res.path("status").asText())) {
            log.warn("Flutterwave transfer failed: {}", res);
            throw ApiException.bad("Transfer failed: " + (res == null ? "no response" : res.path("message").asText()));
        }
        return res.path("data").path("id").asText();
    }
}
