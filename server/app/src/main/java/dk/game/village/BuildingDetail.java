package dk.game.village;

import dk.game.rules.Resources;
import java.util.List;

/**
 * What one building does. {@code effect} names the kind of value ({@code production_per_hour},
 * {@code storage_capacity}, {@code population_cap}, {@code build_time_percent}, {@code training_time_percent},
 * {@code defense_bonus_percent}); {@code currentValue} is at the built level, {@code upcoming} lists the next
 * levels after everything already queued, with their cost and build time.
 */
public record BuildingDetail(String key, int level, int queuedLevel, int maxLevel, String effect,
                             double currentValue, List<Row> upcoming) {

    public record Row(int level, double value, Resources cost, long buildSeconds, long population) {
    }
}
