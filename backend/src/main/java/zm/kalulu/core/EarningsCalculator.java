package zm.kalulu.core;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Groups a driver's earnings into bars for the weekly / monthly / annual graph. */
public final class EarningsCalculator {

    public enum Period { WEEKLY, MONTHLY, ANNUAL }

    public record Entry(LocalDate date, BigDecimal amount) {}

    public record Bucket(String label, LocalDate start, BigDecimal amount) {}

    private static final DateTimeFormatter WEEK = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);

    private EarningsCalculator() {}

    /** WEEKLY = last 12 weeks (Sunday-Saturday), MONTHLY = last 12 months, ANNUAL = last 5 years. */
    public static List<Bucket> buckets(Period period, List<Entry> entries, LocalDate today) {
        Map<LocalDate, BigDecimal> totals = new LinkedHashMap<>();
        int count = period == Period.ANNUAL ? 5 : 12;
        LocalDate current = startOf(period, today);
        for (int i = count - 1; i >= 0; i--) {
            totals.put(minus(period, current, i), BigDecimal.ZERO);
        }
        for (Entry e : entries) {
            LocalDate key = startOf(period, e.date());
            if (totals.containsKey(key)) {
                totals.put(key, totals.get(key).add(e.amount()));
            }
        }
        List<Bucket> result = new ArrayList<>();
        for (Map.Entry<LocalDate, BigDecimal> t : totals.entrySet()) {
            result.add(new Bucket(label(period, t.getKey()), t.getKey(), t.getValue()));
        }
        return result;
    }

    static LocalDate startOf(Period p, LocalDate d) {
        switch (p) {
            case WEEKLY: return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
            case MONTHLY: return d.withDayOfMonth(1);
            case ANNUAL: default: return d.withDayOfYear(1);
        }
    }

    private static LocalDate minus(Period p, LocalDate d, int n) {
        switch (p) {
            case WEEKLY: return d.minusWeeks(n);
            case MONTHLY: return d.minusMonths(n);
            case ANNUAL: default: return d.minusYears(n);
        }
    }

    private static String label(Period p, LocalDate d) {
        switch (p) {
            case WEEKLY: return d.format(WEEK);
            case MONTHLY: return d.format(MONTH);
            case ANNUAL: default: return String.valueOf(d.getYear());
        }
    }
}
