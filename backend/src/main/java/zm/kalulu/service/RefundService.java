package zm.kalulu.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import zm.kalulu.common.ApiException;
import zm.kalulu.domain.*;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.PaymentRepository;

import java.time.Instant;

/**
 * Automatic full refunds through Flutterwave when a paid order is cancelled.
 * Flow: REFUND_DUE -> REFUNDING (claimed, so two workers never refund twice) -> REFUNDED.
 * If Flutterwave fails, the order goes back to REFUND_DUE and is retried every 30 minutes.
 */
@Service
public class RefundService {
    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    /** Published inside the cancelling transaction; handled after it is saved. */
    public record RefundRequested(Long orderId) {}

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final FlutterwaveClient flutterwave;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public RefundService(OrderRepository orders, PaymentRepository payments, FlutterwaveClient flutterwave,
                         NotificationService notifications, JdbcTemplate jdbc, PlatformTransactionManager txManager) {
        this.orders = orders;
        this.payments = payments;
        this.flutterwave = flutterwave;
        this.notifications = notifications;
        this.jdbc = jdbc;
        // Always a NEW transaction: this also runs right after the cancelling transaction has committed,
        // where joining that finished transaction would silently not save anything.
        this.tx = new TransactionTemplate(txManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRefundRequested(RefundRequested e) {
        try {
            refundOrder(e.orderId());
        } catch (Exception ex) {
            log.warn("Refund for order {} will be retried: {}", e.orderId(), ex.getMessage());
        }
    }

    /** Retries refunds that failed earlier (e.g. Flutterwave was down). */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT30M")
    public void retryWaitingRefunds() {
        for (Order o : orders.findByPaymentStatus(PaymentStatus.REFUND_DUE)) {
            try {
                refundOrder(o.getId());
            } catch (Exception ex) {
                log.warn("Refund for order {} failed again: {}", o.getId(), ex.getMessage());
            }
        }
    }

    /** Sends the full amount back. Returns the order's payment status afterwards. */
    public PaymentStatus refundOrder(Long orderId) {
        // 1. Claim the refund. Only one caller can move it from REFUND_DUE to REFUNDING.
        Integer claimed = tx.execute(s -> jdbc.update(
                "UPDATE orders SET payment_status = 'REFUNDING', version = version + 1 "
                        + "WHERE id = ? AND payment_status = 'REFUND_DUE'", orderId));
        if (claimed == null || claimed == 0) {
            return orders.findById(orderId).map(Order::getPaymentStatus)
                    .orElseThrow(() -> ApiException.notFound("Order not found"));
        }

        // 2. Ask Flutterwave (outside any database transaction).
        Payment p = tx.execute(s -> payments.findFirstByOrderIdAndStatusOrderByPaidAtDesc(orderId, PaymentStatus.PAID)
                .orElse(null));
        String refundId;
        try {
            if (p == null || p.getProviderTxId() == null) {
                throw new IllegalStateException("no successful payment found for this order");
            }
            refundId = flutterwave.devMode() || p.getProviderTxId().startsWith("DEV-")
                    ? "DEV-REFUND-" + p.getId() // dev mode: pretend
                    : flutterwave.refund(p.getProviderTxId(), p.getAmount());
        } catch (Exception ex) {
            tx.executeWithoutResult(s -> jdbc.update(
                    "UPDATE orders SET payment_status = 'REFUND_DUE', version = version + 1 WHERE id = ?", orderId));
            log.warn("Refund for order {} failed: {}", orderId, ex.getMessage());
            return PaymentStatus.REFUND_DUE;
        }

        // 3. Record it and tell the customer.
        tx.executeWithoutResult(s -> {
            Order o = orders.findById(orderId).orElseThrow();
            o.setPaymentStatus(PaymentStatus.REFUNDED);
            orders.save(o);
            Payment pay = payments.findById(p.getId()).orElseThrow();
            pay.setStatus(PaymentStatus.REFUNDED);
            pay.setRefundId(refundId);
            pay.setRefundedAt(Instant.now());
            payments.save(pay);
            notifications.send(o.getCustomer(), "Refund sent",
                    "K" + pay.getAmount() + " for order " + o.getCode()
                            + " is on its way back to your mobile money or card. It can take a few days to show.",
                    o.getId());
        });
        log.info("Refunded order {} (refund {})", orderId, refundId);
        return PaymentStatus.REFUNDED;
    }
}
