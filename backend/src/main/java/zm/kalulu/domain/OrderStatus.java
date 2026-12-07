package zm.kalulu.domain;

/**
 * Food delivery:  PENDING_PAYMENT -> PLACED -> ACCEPTED -> PREPARING -> READY -> PICKED_UP -> DELIVERED
 * Pickup:         PENDING_PAYMENT -> PLACED -> ACCEPTED -> PREPARING -> READY -> COMPLETED
 * Rides/parcels:  PENDING_PAYMENT -> PLACED -> DRIVER_ASSIGNED -> PICKED_UP -> DELIVERED
 * (Cash orders skip PENDING_PAYMENT.) Any order can become CANCELLED before it is picked up.
 */
public enum OrderStatus {
    PENDING_PAYMENT, PLACED, ACCEPTED, PREPARING, READY,
    DRIVER_ASSIGNED, PICKED_UP, DELIVERED, COMPLETED, CANCELLED;

    public boolean isFinished() {
        return this == DELIVERED || this == COMPLETED || this == CANCELLED;
    }
}
