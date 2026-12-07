package zm.kalulu.domain;

/** Who a user is in the app. Each role sees a different part of the Kalulu app. */
public enum Role {
    CUSTOMER,    // orders food, rides, parcels
    BUSINESS,    // shops/restaurants buying in bulk from suppliers (e.g. Zambeef)
    RESTAURANT,  // restaurant or cafe owner (Kalu Eats)
    DRIVER,      // bike, car or truck driver
    ADMIN        // Kalulu staff
}
