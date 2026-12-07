package zm.kalulu;

import org.junit.jupiter.api.Test;
import zm.kalulu.core.EarningsCalculator;
import zm.kalulu.core.PayoutCalculator;
import zm.kalulu.core.PricingCalculator;
import zm.kalulu.domain.ServiceType;
import zm.kalulu.domain.VehicleType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreLogicTest {

    @Test
    void picksVehicleByWeight() {
        assertEquals(VehicleType.BIKE, PricingCalculator.vehicleFor(ServiceType.PARCEL, 20, 20, 500));
        assertEquals(VehicleType.CAR, PricingCalculator.vehicleFor(ServiceType.PARCEL, 21, 20, 500));
        assertEquals(VehicleType.TRUCK, PricingCalculator.vehicleFor(ServiceType.PARCEL, 501, 20, 500));
        assertEquals(VehicleType.CAR, PricingCalculator.vehicleFor(ServiceType.RIDE, 0, 20, 500));
        assertNull(PricingCalculator.vehicleFor(ServiceType.PICKUP, 0, 20, 500));
    }

    @Test
    void fares() {
        assertEquals(new BigDecimal("45"), PricingCalculator.fare(ServiceType.PARCEL, VehicleType.BIKE, 5, 3, 0));
        assertEquals(new BigDecimal("135"), PricingCalculator.fare(ServiceType.RIDE, VehicleType.CAR, 10, 0, 2));
        assertEquals(new BigDecimal("0"), PricingCalculator.fare(ServiceType.PICKUP, null, 0, 0, 0));
    }

    @Test
    void driverWithCashOwesTheDifference() {
        var r = PayoutCalculator.calculate(List.of(
                new PayoutCalculator.Job(new BigDecimal("50"), BigDecimal.ZERO),
                new PayoutCalculator.Job(new BigDecimal("30"), new BigDecimal("130"))));
        assertEquals(new BigDecimal("80"), r.gross());
        assertEquals(new BigDecimal("-50"), r.net());
    }

    @Test
    void payoutWeekRunsSundayToSaturday() {
        assertEquals(LocalDate.of(2026, 11, 29), PayoutCalculator.lastCompleteWeekStart(LocalDate.of(2026, 12, 6)));
    }

    @Test
    void earningsGraphBuckets() {
        var bars = EarningsCalculator.buckets(EarningsCalculator.Period.WEEKLY,
                List.of(new EarningsCalculator.Entry(LocalDate.of(2026, 12, 1), new BigDecimal("40"))),
                LocalDate.of(2026, 12, 2));
        assertEquals(12, bars.size());
        assertEquals(new BigDecimal("40"), bars.get(11).amount());
    }
}
