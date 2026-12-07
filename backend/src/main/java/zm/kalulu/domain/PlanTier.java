package zm.kalulu.domain;

import java.util.List;

/**
 * Restaurant subscription plans (price in Kwacha per billing period, see kalulu.pricing.plan-days).
 * Each plan includes everything in the plans below it.
 */
public enum PlanTier {
    FREE(0, 15, false, List.of(
            "15 menu slots", "Real-time order tracking", "Delivery notifications",
            "Basic customer support", "Multiple payment options")),
    STANDARD(2500, 25, false, List.of(
            "Everything in Free", "25 menu slots", "Order history",
            "Customer service", "TikTok advertisement")),
    PLUS(4500, 45, false, List.of(
            "Everything in Standard", "45 menu slots", "Labeled delivery packaging",
            "Advertisement through social media")),
    PREMIUM(30000, Integer.MAX_VALUE, false, List.of(
            "Everything in Plus", "Unlimited menu slots",
            "Your label on carrier bags in your area (5 carrier bags)",
            "Social media advertisements", "Labeled delivery packaging")),
    PRO(50000, Integer.MAX_VALUE, true, List.of(
            "Everything in Premium", "Billboard advertisement", "Carrier bag advertisement",
            "Social media advertisement", "Dedicated account support", "Podcast promotions"));

    public final int price;          // for PRO this is the starting price (K50,000 - K150,000)
    public final int slots;          // how many menu items the restaurant can list
    public final boolean customPrice; // PRO is priced by Kalulu staff after a conversation
    public final List<String> features;

    PlanTier(int price, int slots, boolean customPrice, List<String> features) {
        this.price = price;
        this.slots = slots;
        this.customPrice = customPrice;
        this.features = features;
    }

    public boolean unlimited() { return slots == Integer.MAX_VALUE; }
}
