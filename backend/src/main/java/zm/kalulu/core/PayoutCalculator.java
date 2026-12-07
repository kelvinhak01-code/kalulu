package zm.kalulu.core;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * Weekly payouts (paid every Sunday).
 *
 * DRIVERS:  earn the full fare of every job they finished in the week.
 *           If a customer paid the driver in CASH, the driver is holding money that belongs to
 *           the restaurant and Kalulu (food price + service fee), so that cash is subtracted.
 *           net = sum(fares) - sum(cash collected)
 *
 * RESTAURANTS: earn the food price (items total) of every finished order.
 *           For PICKUP orders paid in cash at the counter, the restaurant already holds the money
 *           (including Kalulu's service fee), so that cash is subtracted.
 *           net = sum(items totals) - sum(cash collected at counter)
 *
 * A negative net means the driver/restaurant owes Kalulu that amount.
 */
public final class PayoutCalculator {

    private PayoutCalculator() {}

    /** One finished job. earning = fare (drivers) or items total (restaurants). */
    public record Job(BigDecimal earning, BigDecimal cashCollected) {}

    public record Result(int jobs, BigDecimal gross, BigDecimal cashCollected, BigDecimal net) {}

    public static Result calculate(List<Job> jobs) {
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal cash = BigDecimal.ZERO;
        for (Job j : jobs) {
            gross = gross.add(j.earning());
            cash = cash.add(j.cashCollected());
        }
        return new Result(jobs.size(), gross, cash, gross.subtract(cash));
    }

    /**
     * The payout week runs Sunday to Saturday. Given any date, returns the Sunday that
     * starts the most recent COMPLETE week before that date. Payout on Sunday 6 Dec 2026 covers Sun 29 Nov - Sat 5 Dec.
     */
    public static LocalDate lastCompleteWeekStart(LocalDate today) {
        LocalDate thisWeekSunday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        return thisWeekSunday.minusWeeks(1);
    }
}
