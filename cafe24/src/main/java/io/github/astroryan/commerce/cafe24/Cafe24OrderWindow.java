package io.github.astroryan.commerce.cafe24;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * The date range of one order search, both ends included, in whole seconds. Cafe24 lists orders only
 * inside a range of {@code start_date} and {@code end_date} of at most three months, and pages a
 * range by offset up to a hard cap. The adapter therefore reads a query as a row of windows, newest
 * first, and halves a window that holds more orders than paging can reach.
 *
 * <p>Not confirmed with a mall: the zone the search dates are read in, the exact length Cafe24
 * accepts, and that a range before the mall existed is answered with no orders instead of an error.
 */
record Cafe24OrderWindow(Instant start, Instant end) {

    /** The zone of the search dates: every date of the reference has the offset +09:00. */
    static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    /** "The search period cannot exceed 3 months per call"; one day less, so that an inclusive count never exceeds it. */
    static final Period LONGEST = Period.ofMonths(3).minusDays(1);
    /** Where a query without {@code createdAfter} stops: Cafe24's hosted shops did not exist before. */
    static final Instant EARLIEST = LocalDateTime.of(2003, 1, 1, 0, 0).atZone(ZONE).toInstant();

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZONE);

    /** The newest window of the range from {@code lower} to {@code upper}. */
    static Cafe24OrderWindow newest(Instant lower, Instant upper) {
        return ending(lower, upper.truncatedTo(ChronoUnit.SECONDS));
    }

    private static Cafe24OrderWindow ending(Instant lower, Instant end) {
        Instant start = ZonedDateTime.ofInstant(end, ZONE).minus(LONGEST).toInstant();
        return new Cafe24OrderWindow(start.isBefore(lower) ? lower : start, end);
    }

    /** The window before this one, or null when this one reaches {@code lower}. */
    Cafe24OrderWindow before(Instant lower) {
        Instant end = start.minusSeconds(1);
        return end.isBefore(lower) ? null : ending(lower, end);
    }

    boolean canHalve() {
        return end.isAfter(start);
    }

    /** The newer half; what {@link #before} then returns starts where it ends. */
    Cafe24OrderWindow newerHalf() {
        return new Cafe24OrderWindow(start.plusSeconds(Duration.between(start, end).getSeconds() / 2 + 1), end);
    }

    String startDate() {
        return FORMAT.format(start);
    }

    String endDate() {
        return FORMAT.format(end);
    }

    /** A bound of the range from a filter: up to the next whole second for a lower bound, down for an upper one. */
    static Instant wholeSecond(Instant bound, boolean lower) {
        Instant floor = bound.truncatedTo(ChronoUnit.SECONDS);
        return lower && floor.isBefore(bound) ? floor.plusSeconds(1) : floor;
    }
}
