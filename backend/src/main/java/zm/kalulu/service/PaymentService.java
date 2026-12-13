package zm.kalulu.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import zm.kalulu.common.ApiException;
import zm.kalulu.config.KaluluProperties;
import zm.kalulu.domain.*;
import zm.kalulu.repo.OrderRepository;
import zm.kalulu.repo.PaymentRepository;
import zm.kalulu.repo.RestaurantRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * All money coming IN goes through the Flutterwave gateway:
 *  - customers paying for orders (mobile money / card)
 *  - restaurants paying for their plan
 * Cash orders do not create a Payment.
 */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final OrderRepository orders;
    private final RestaurantRepository restaurants;
    private final FlutterwaveClient flutterwave;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;
    private final KaluluProperties props;

    public PaymentService(PaymentRepository payments, OrderRepository orders, RestaurantRepository restaurants,
                          FlutterwaveClient flutterwave, NotificationService notifications,
                          ApplicationEventPublisher events, KaluluProperties props) {
        this.events = events;
        this.payments = payments;
        this.orders = orders;
        this.restaurants = restaurants;
        this.flutterwave = flutterwave;
        this.notifications = notifications;
        this.props = props;
    }

    @Transactional
    public Payment startOrderPayment(Order order) {
        Payment p = new Payment();
        p.setTxRef("KAL-ORD-" + order.getId() + "-" + shortId());
        p.setPurpose(PaymentPurpose.ORDER);
        p.setOrder(order);
        p.setPayer(order.getCustomer());
        p.setAmount(order.getTotal());
        payments.save(p);
        p.setCheckoutLink(checkoutLink(p, "Kalulu order " + order.getCode()));
        return p;
    }

    @Transactional
    public Payment startPlanPayment(Restaurant r, PlanTier plan) {
        Payment p = new Payment();
        p.setTxRef("KAL-PLAN-" + r.getId() + "-" + shortId());
        p.setPurpose(PaymentPurpose.PLAN);
        p.setRestaurant(r);
        p.setPlan(plan);
        p.setPayer(r.getOwner());
        p.setAmount(java.math.BigDecimal.valueOf(plan.price));
        payments.save(p);
        p.setCheckoutLink(checkoutLink(p, "Kalulu " + plan.name() + " plan"));
        return p;
    }

    private String checkoutLink(Payment p, String title) {
        if (flutterwave.devMode()) {
            // DEV MODE: opening this link pretends the payment succeeded.
            return props.publicBaseUrl() + "/api/payments/dev-pay/" + p.getTxRef();
        }
        User payer = p.getPayer();
        return flutterwave.createCheckout(p.getTxRef(), p.getAmount(), payer.getFullName(), payer.getPhone(),
                payer.getEmail(), props.publicBaseUrl() + "/api/payments/return", title);
    }

    /** Checks with Flutterwave and updates the order/plan. Safe to call many times. */
    @Transactional
    public Payment verify(String txRef) {
        Payment p = payments.findByTxRef(txRef).orElseThrow(() -> ApiException.notFound("Payment not found"));
        if (p.getStatus() == PaymentStatus.PAID || flutterwave.devMode()) {
            return p; // already done, or dev mode (use dev-pay link)
        }
        FlutterwaveClient.Verification v = flutterwave.verifyByReference(txRef);
        boolean ok = v.successful()
                && props.flutterwave().currency().equalsIgnoreCase(v.currency())
                && v.amount().compareTo(p.getAmount()) >= 0;
        if (ok) {
            markPaid(p, v.providerTxId());
        } else {
            log.info("Payment {} not successful yet (status from Flutterwave: {})", txRef, v);
        }
        return p;
    }

    /** DEV MODE only: simulate a successful payment. */
    @Transactional
    public Payment devPay(String txRef) {
        if (!flutterwave.devMode()) throw ApiException.forbidden("Dev payments are disabled");
        Payment p = payments.findByTxRef(txRef).orElseThrow(() -> ApiException.notFound("Payment not found"));
        if (p.getStatus() != PaymentStatus.PAID) markPaid(p, "DEV-" + shortId());
        return p;
    }

    private void markPaid(Payment p, String providerTxId) {
        p.setStatus(PaymentStatus.PAID);
        p.setProviderTxId(providerTxId);
        p.setPaidAt(Instant.now());

        if (p.getPurpose() == PaymentPurpose.ORDER) {
            Order o = p.getOrder();
            if (o.getStatus() == OrderStatus.CANCELLED) {
                // Paid after cancelling (e.g. finished paying on the Flutterwave page late): give it all back.
                o.setPaymentStatus(PaymentStatus.REFUND_DUE);
                orders.save(o);
                events.publishEvent(new RefundService.RefundRequested(o.getId()));
                payments.save(p);
                return;
            }
            o.setPaymentStatus(PaymentStatus.PAID);
            if (o.getStatus() == OrderStatus.PENDING_PAYMENT) {
                o.setStatus(OrderStatus.PLACED);
                orders.save(o);
                notifications.send(o.getCustomer(), "Payment received",
                        "Your order " + o.getCode() + " has been placed.", o.getId());
                if (o.getRestaurant() != null) {
                    notifications.send(o.getRestaurant().getOwner(), "New order " + o.getCode(),
                            "You have a new " + (o.getServiceType() == ServiceType.PICKUP ? "pickup" : "delivery")
                                    + " order worth K" + o.getItemsTotal(), o.getId());
                }
            }
        } else if (p.getPurpose() == PaymentPurpose.PLAN) {
            Restaurant r = p.getRestaurant();
            LocalDate today = LocalDate.now(ZoneId.of(props.timezone()));
            LocalDate from = r.getPlan() == p.getPlan() && r.getPlanPaidUntil() != null
                    && r.getPlanPaidUntil().isAfter(today) ? r.getPlanPaidUntil() : today;
            r.setPlan(p.getPlan());
            r.setPlanPaidUntil(from.plusDays(props.pricing().planDays()));
            restaurants.save(r);
            notifications.send(r.getOwner(), "Plan activated",
                    "Your " + p.getPlan().name() + " plan is active until " + r.getPlanPaidUntil(), null);
        }
        payments.save(p);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
