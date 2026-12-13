package zm.kalulu.domain;

/**
 * REFUND_DUE: cancelled after paying, refund not sent yet (retried automatically).
 * REFUNDING:  refund request is being sent to Flutterwave right now.
 * REFUNDED:   Flutterwave accepted the refund; the money goes back to the customer's wallet/card.
 */
public enum PaymentStatus { UNPAID, PENDING, PAID, FAILED, REFUND_DUE, REFUNDING, REFUNDED }
