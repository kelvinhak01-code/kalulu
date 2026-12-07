package zm.kalulu.core;

import zm.kalulu.domain.ServiceType;
import zm.kalulu.domain.VehicleType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * All Kalulu prices are worked out here. Plain Java (no Spring) so it is easy to read and test.
 *
 * Money rules from the business plan:
 *  - The driver keeps 100% of the trip fare. Kalulu takes NO percentage.
 *  - Kalulu earns a flat service fee on every transaction (rides, deliveries, pickups).
 *
 * The fares below are starting values. Change them here to suit the market.
 */
public final class PricingCalculator {

    /** Roads are not straight lines; multiply straight-line distance by this. */
    public static final double ROAD_FACTOR = 1.3;

    private PricingCalculator() {}

    /** Straight-line distance between two GPS points, in kilometres. */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Estimated road distance through a list of points {lat, lng} in order (pickup, stops..., drop-off). */
    public static double routeKm(List<double[]> points) {
        double total = 0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1);
            double[] b = points.get(i);
            total += haversineKm(a[0], a[1], b[0], b[1]);
        }
        return Math.round(total * ROAD_FACTOR * 10.0) / 10.0;
    }

    /**
     * Picks the vehicle for a job.
     * Kalu Deli rule: light items go on a bike; heavier items are collected by a car or truck.
     */
    public static VehicleType vehicleFor(ServiceType type, double weightKg, double bikeMaxKg, double carMaxKg) {
        switch (type) {
            case PICKUP:
                return null; // customer collects it themselves
            case RIDE:
                return VehicleType.CAR;
            case FOOD_DELIVERY:
            case PARCEL:
                if (weightKg <= bikeMaxKg) return VehicleType.BIKE;
                return weightKg <= carMaxKg ? VehicleType.CAR : VehicleType.TRUCK;
            case CITY_TO_CITY:
            case BULK:
            default:
                return weightKg <= carMaxKg ? VehicleType.CAR : VehicleType.TRUCK;
        }
    }

    /** The trip fare that goes 100% to the driver. */
    public static BigDecimal fare(ServiceType type, VehicleType vehicle, double km, double weightKg, int extraStops) {
        double fare;
        switch (type) {
            case PICKUP:
                fare = 0;
                break;
            case RIDE:
                fare = 25 + 9 * km + 10 * extraStops;
                break;
            case CITY_TO_CITY:
                fare = baseFor(vehicle) + 2 * km + 3 * weightKg;
                break;
            case BULK:
                fare = baseFor(vehicle) + perKmFor(vehicle) * km + 1.5 * Math.max(0, weightKg - 100);
                break;
            case FOOD_DELIVERY:
            case PARCEL:
            default:
                fare = baseFor(vehicle) + perKmFor(vehicle) * km;
                break;
        }
        // Round up to the next whole Kwacha
        return BigDecimal.valueOf(fare).setScale(0, RoundingMode.CEILING);
    }

    private static double baseFor(VehicleType v) {
        if (v == null) return 0;
        switch (v) {
            case BIKE: return 15;
            case CAR: return 30;
            case TRUCK: default: return 150;
        }
    }

    private static double perKmFor(VehicleType v) {
        if (v == null) return 0;
        switch (v) {
            case BIKE: return 6;
            case CAR: return 10;
            case TRUCK: default: return 25;
        }
    }
}
