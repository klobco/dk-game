package dk.game.village;

import dk.game.rules.Resources;

/**
 * What one building does. {@code effect} names the kind of value ({@code production_per_hour},
 * {@code storage_capacity}, {@code population_cap}, {@code build_time_percent}, {@code training_time_percent},
 * {@code defense_bonus_percent}); {@code currentValue} is at the built level, {@code next} is the next
 * level after everything already queued, with its cost and build time ({@code null} at max level).
 */
public record BuildingDetail(String key, int level, int queuedLevel, int maxLevel, String effect,
                             double currentValue, Row next) {

    public record Row(int level, double value, Resources cost, long buildSeconds, long population) {
    }
}
