package dk.game.rules;

import java.time.Duration;
import java.util.function.DoubleSupplier;

/** Allegiance of villages and how Envoys lower it. Values under {@code conquest} in the balance data. */
public final class ConquestRules {

    public static final double FULL = 100;

    private ConquestRules() {
    }

    /** Allegiance after {@code elapsed} of regaining it, never above 100. */
    public static double allegianceAfter(GameConfig config, double stored, Duration elapsed, double worldPace) {
        if (stored >= FULL || elapsed.isNegative() || elapsed.isZero()) {
            return Math.min(FULL, stored);
        }
        double hours = elapsed.toNanos() / 3_600_000_000_000d;
        return Math.min(FULL, stored + hours * config.conquest().allegianceRegenPerHour() * worldPace);
    }

    /**
     * Allegiance taken by {@code envoys} surviving Envoys, each a random amount between the minimum and
     * maximum; {@code random} returns values in [0, 1).
     */
    public static double drop(GameConfig config, long envoys, DoubleSupplier random) {
        ConquestSettings c = config.conquest();
        double total = 0;
        for (long i = 0; i < envoys; i++) {
            total += c.allegianceDropMin() + random.getAsDouble() * (c.allegianceDropMax() - c.allegianceDropMin());
        }
        return total;
    }
}
