package dk.game.rules;

import java.util.EnumMap;
import java.util.Map;

/**
 * Abandoned villages: placed near each new player so there is something to raid from day one.
 * They have no owner and no troops, but they produce resources like any village.
 *
 * @param perNewPlayer how many appear around each player who joins
 * @param minDistance  closest they may be to the new player, in tiles
 * @param maxDistance  farthest they may be
 * @param resources    what they start with
 * @param buildings    their building levels
 */
public record AbandonedSettings(int perNewPlayer, int minDistance, int maxDistance, Resources resources,
                                Map<BuildingType, Integer> buildings) {

    public AbandonedSettings {
        buildings = new EnumMap<>(buildings);
    }
}
