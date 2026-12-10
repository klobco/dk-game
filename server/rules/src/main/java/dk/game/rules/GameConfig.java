package dk.game.rules;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * All balance values for a world, loaded from a JSON file so they can be tuned without code changes.
 * Every formula that depends on balance lives here or in {@link ResourceCalculator}.
 */
public record GameConfig(
        String version,
        Resources startResources,
        Map<BuildingType, Integer> startBuildings,
        Map<BuildingType, BuildingDef> buildings,
        double keepSpeedupPerLevel,
        int buildQueueSize) {

    public static final String DEFAULT_RESOURCE = "/balance/default.json";

    public GameConfig {
        if (buildQueueSize < 1) {
            throw new IllegalArgumentException("Balance config " + version + " needs buildQueueSize >= 1");
        }
        startBuildings = new EnumMap<>(startBuildings);
        buildings = new EnumMap<>(buildings);
        for (BuildingType type : BuildingType.values()) {
            if (!buildings.containsKey(type)) {
                throw new IllegalArgumentException("Balance config " + version + " has no building " + type.key());
            }
        }
    }

    public static GameConfig loadDefault() {
        return load(DEFAULT_RESOURCE);
    }

    public static GameConfig load(String classpathResource) {
        try (InputStream in = GameConfig.class.getResourceAsStream(classpathResource)) {
            if (in == null) {
                throw new IllegalArgumentException("Balance config not found: " + classpathResource);
            }
            JsonMapper mapper = JsonMapper.builder()
                    .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                    .build();
            return mapper.readValue(in, GameConfig.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public BuildingDef building(BuildingType type) {
        return buildings.get(type);
    }

    /** Cost to upgrade a building to {@code level}, rounded to whole units. */
    public Resources upgradeCost(BuildingType type, int level) {
        BuildingDef def = building(type);
        double multiplier = Math.pow(def.costFactor(), level - 1);
        return def.baseCost().times(multiplier).floor();
    }

    /** Seconds to upgrade a building to {@code level}; a higher Keep and a faster world shorten it. */
    public long buildSeconds(BuildingType type, int level, int keepLevel, double worldSpeed) {
        double seconds = building(type).buildTime().at(level)
                * Math.pow(1 - keepSpeedupPerLevel, keepLevel)
                / worldSpeed;
        return Math.max(1, Math.round(seconds));
    }

    /** Resources produced per hour by a village with these building levels. */
    public Resources productionPerHour(Map<BuildingType, Integer> levels, double worldSpeed) {
        return Resources.of(
                        production(BuildingType.SAWMILL, levels),
                        production(BuildingType.QUARRY, levels),
                        production(BuildingType.MINE, levels))
                .times(worldSpeed);
    }

    /** Maximum amount of each resource the village can store. */
    public double storageCapacity(Map<BuildingType, Integer> levels) {
        return Math.floor(building(BuildingType.STOREHOUSE).capacity().at(levelOf(levels, BuildingType.STOREHOUSE)));
    }

    /** Population the village can support. */
    public long populationCap(Map<BuildingType, Integer> levels) {
        return (long) Math.floor(building(BuildingType.GRANARY).capacity().at(levelOf(levels, BuildingType.GRANARY)));
    }

    /** Population used by all building levels. Units add to this once recruiting exists. */
    public long populationUsed(Map<BuildingType, Integer> levels) {
        long used = 0;
        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            for (int level = 1; level <= entry.getValue(); level++) {
                used += populationForLevel(entry.getKey(), level);
            }
        }
        return used;
    }

    /** Extra population that upgrading a building to {@code level} uses. */
    public long populationForLevel(BuildingType type, int level) {
        return Math.round(building(type).population().at(level));
    }

    private double production(BuildingType type, Map<BuildingType, Integer> levels) {
        return building(type).production().at(levelOf(levels, type));
    }

    private static int levelOf(Map<BuildingType, Integer> levels, BuildingType type) {
        return levels.getOrDefault(type, 0);
    }
}
