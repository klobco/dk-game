package dk.game.rules;

import java.time.Duration;

/**
 * Lazy resource production. A village stores its amounts and the time they were last updated;
 * the current amount is calculated on read instead of ticking every second.
 */
public final class ResourceCalculator {

    private ResourceCalculator() {
    }

    /**
     * Amounts after {@code elapsed} time of production, capped at {@code capacity}.
     * An amount already above the cap (for example after the Storehouse was damaged) is kept, not cut.
     */
    public static Resources accumulate(Resources stored, Resources perHour, double capacity, Duration elapsed) {
        if (elapsed.isNegative() || elapsed.isZero()) {
            return stored;
        }
        double hours = elapsed.toNanos() / 3_600_000_000_000d;
        return new Resources(
                grow(stored.timber(), perHour.timber(), capacity, hours),
                grow(stored.stone(), perHour.stone(), capacity, hours),
                grow(stored.ore(), perHour.ore(), capacity, hours));
    }

    private static double grow(double amount, double perHour, double capacity, double hours) {
        if (amount >= capacity) {
            return amount;
        }
        return Math.min(capacity, amount + perHour * hours);
    }
}
