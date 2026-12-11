package dk.game.rules;

import java.util.Map;

/**
 * Balance values for one building type.
 *
 * @param maxLevel        highest level the building can reach
 * @param baseCost        cost of level 1
 * @param costFactor      cost multiplier per level, per resource
 * @param buildTime       base time in seconds and growth per level (shaped by {@link BuildTimeCurve}), at world
 *                        speed 1 and keep level 0
 * @param population      population used by each level (not cumulative)
 * @param requires        other buildings and the level they must have before this can be built
 * @param production      resources per hour, for the Sawmill, Quarry and Mine; null otherwise
 * @param capacity        storage or population capacity, for the Storehouse and Granary; null otherwise
 */
public record BuildingDef(
        int maxLevel,
        Resources baseCost,
        Resources costFactor,
        Growth buildTime,
        Growth population,
        Map<BuildingType, Integer> requires,
        Growth production,
        Growth capacity) {

    public BuildingDef {
        requires = requires == null ? Map.of() : Map.copyOf(requires);
    }
}
