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
        int buildQueueSize,
        Map<UnitType, UnitDef> units,
        double recruitSpeedupPerLevel,
        BattleSettings battle,
        Growth points,
        AbandonedSettings abandoned) {

    public static final String DEFAULT_RESOURCE = "/balance/default.json";

    public GameConfig {
        if (buildQueueSize < 1) {
            throw new IllegalArgumentException("Balance config " + version + " needs buildQueueSize >= 1");
        }
        startBuildings = new EnumMap<>(startBuildings);
        buildings = new EnumMap<>(buildings);
        units = new EnumMap<>(units);
        if (battle == null || points == null || abandoned == null) {
            throw new IllegalArgumentException("Balance config " + version + " needs battle, points and abandoned");
        }
        for (UnitType type : UnitType.values()) {
            if (!units.containsKey(type)) {
                throw new IllegalArgumentException("Balance config " + version + " has no unit " + type.key());
            }
        }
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

    public UnitDef unit(UnitType type) {
        return units.get(type);
    }

    /** Milliseconds to train one unit; each level of its building above 1 makes training faster. */
    public long recruitMillisPerUnit(UnitType type, int buildingLevel, double worldSpeed) {
        UnitDef def = unit(type);
        double seconds = def.recruitSeconds()
                * Math.pow(1 - recruitSpeedupPerLevel, Math.max(0, buildingLevel - 1))
                / worldSpeed;
        return Math.max(1000, Math.round(seconds * 1000));
    }

    /** Population used by units (at home, away or still in training). */
    public long populationOfUnits(Map<UnitType, Long> counts) {
        long used = 0;
        for (Map.Entry<UnitType, Long> entry : counts.entrySet()) {
            used += entry.getValue() * unit(entry.getKey()).population();
        }
        return used;
    }

    /**
     * Travel time in seconds for a group of units over {@code distance} tiles: the slowest unit sets the pace.
     */
    public long travelSeconds(Iterable<UnitType> types, double distance, double worldSpeed) {
        double slowest = 0;
        for (UnitType type : types) {
            slowest = Math.max(slowest, unit(type).minutesPerTile());
        }
        if (slowest == 0) {
            throw new IllegalArgumentException("No units to travel");
        }
        return Math.max(1, Math.round(slowest * 60 * distance / worldSpeed));
    }

    /**
     * What a building does at a level, as one number: production per hour (resource buildings), capacity
     * (Storehouse, Granary) or a percentage (Keep build time, Barracks/Stables training time, Rampart defense).
     * {@link #effectKey(BuildingType)} names which one, so clients can label it.
     */
    public double effectAt(BuildingType type, int level, double worldSpeed) {
        if (level <= 0) {
            return switch (type) {
                case KEEP, BARRACKS, STABLES -> 100;
                default -> 0;
            };
        }
        return switch (type) {
            case KEEP -> 100 * Math.pow(1 - keepSpeedupPerLevel, level);
            case SAWMILL, QUARRY, MINE -> building(type).production().at(level) * worldSpeed;
            case STOREHOUSE, GRANARY -> Math.floor(building(type).capacity().at(level));
            case BARRACKS, STABLES -> 100 * Math.pow(1 - recruitSpeedupPerLevel, level - 1);
            case RAMPART -> 100 * battle.rampartDefensePerLevel() * level;
        };
    }

    public static String effectKey(BuildingType type) {
        return switch (type) {
            case KEEP -> "build_time_percent";
            case SAWMILL, QUARRY, MINE -> "production_per_hour";
            case STOREHOUSE -> "storage_capacity";
            case GRANARY -> "population_cap";
            case BARRACKS, STABLES -> "training_time_percent";
            case RAMPART -> "defense_bonus_percent";
        };
    }

    /** Ranking points of a village: every building level is worth {@code points.at(level)}, rounded. */
    public long villagePoints(Map<BuildingType, Integer> levels) {
        long total = 0;
        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            for (int level = 1; level <= entry.getValue(); level++) {
                total += Math.round(points.at(level));
            }
        }
        return total;
    }

    /** Resources a group of units can carry home. */
    public long carryCapacity(Map<UnitType, Long> counts) {
        long carry = 0;
        for (Map.Entry<UnitType, Long> entry : counts.entrySet()) {
            carry += entry.getValue() * unit(entry.getKey()).carry();
        }
        return carry;
    }

    private double production(BuildingType type, Map<BuildingType, Integer> levels) {
        return building(type).production().at(levelOf(levels, type));
    }

    private static int levelOf(Map<BuildingType, Integer> levels, BuildingType type) {
        return levels.getOrDefault(type, 0);
    }
}
