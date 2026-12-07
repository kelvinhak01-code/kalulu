package zm.kalulu.domain;

/** The 6 kinds of jobs Kalulu handles. */
public enum ServiceType {
    FOOD_DELIVERY,  // Kalu Eats: restaurant -> customer
    PICKUP,         // Kalu Eats: customer buys in the app and collects at the restaurant
    PARCEL,         // Kalu Deli: send an item; bike if light, car/truck if heavy
    CITY_TO_CITY,   // send items between cities (e.g. Lusaka -> Kitwe)
    BULK,           // business delivery: suppliers -> shops/restaurants
    RIDE            // passenger rides with optional extra stops
}
