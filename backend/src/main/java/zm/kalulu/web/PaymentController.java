package zm.kalulu.web;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.Payment;
import zm.kalulu.domain.Role;
import zm.kalulu.domain.User;
import zm.kalulu.service.FlutterwaveClient;
import zm.kalulu.service.PaymentService;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;
    private final FlutterwaveClient flutterwave;

    public PaymentController(PaymentService payments, FlutterwaveClient flutterwave) {
        this.payments = payments;
        this.flutterwave = flutterwave;
    }

    /** The app calls this after the customer returns from the payment page. */
    @PostMapping("/verify/{txRef}")
    public Map<String, Object> verify(@AuthenticationPrincipal User user, @PathVariable String txRef) {
        Payment p = payments.verify(txRef);
        if (!p.getPayer().getId().equals(user.getId()) && user.getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Not your payment");
        }
        return Map.of("txRef", p.getTxRef(), "status", p.getStatus().name());
    }

    /** Flutterwave calls this when a payment finishes. Set this URL in your Flutterwave dashboard. */
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestHeader(value = "verif-hash", required = false) String hash,
                                        @RequestBody JsonNode body) {
        if (!flutterwave.webhookHashMatches(hash)) return ResponseEntity.status(401).build();
        String txRef = body.path("data").path("tx_ref").asText(null);
        if (txRef != null) {
            try {
                payments.verify(txRef); // always re-check with Flutterwave, never trust the webhook body alone
            } catch (ApiException ignored) {
                // unknown reference: ignore
            }
        }
        return ResponseEntity.ok().build();
    }

    /** Flutterwave sends the customer's browser here after paying. */
    @GetMapping(value = "/return", produces = MediaType.TEXT_HTML_VALUE)
    public String returned(@RequestParam(name = "tx_ref", required = false) String txRef) {
        if (txRef != null) {
            try { payments.verify(txRef); } catch (Exception ignored) { }
        }
        return page("Thank you!", "You can now go back to the Kalulu app.");
    }

    /** DEV MODE ONLY (no Flutterwave key set): opening this link simulates a successful payment. */
    @GetMapping(value = "/dev-pay/{txRef}", produces = MediaType.TEXT_HTML_VALUE)
    public String devPay(@PathVariable String txRef) {
        payments.devPay(txRef);
        return page("Test payment successful", "This was a simulated payment (dev mode). Go back to the Kalulu app.");
    }

    private static String page(String title, String text) {
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>Kalulu</title></head><body style='font-family:sans-serif;text-align:center;padding:48px'>"
                + "<h2 style='color:#E8641B'>" + title + "</h2><p>" + text + "</p></body></html>";
    }
}
