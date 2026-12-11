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
        BuildTimeCurve buildTimeCurve,
        int buildQueueSize,
        Map<UnitType, UnitDef> units,
        double recruitSpeedupPerLevel,
        BattleSettings battle,
        Growth points,
        AbandonedSettings abandoned,
        SmithySettings smithy,
        SiegeSettings siege,
        MarketSettings market,
        ConquestSettings conquest,
        NpcSettings npc,
        TribeSettings tribes) {

    public static final String DEFAULT_RESOURCE = "/balance/default.json";

    public GameConfig {
        if (buildQueueSize < 1) {
            throw new IllegalArgumentException("Balance config " + version + " needs buildQueueSize >= 1");
        }
        startBuildings = new EnumMap<>(startBuildings);
        buildings = new EnumMap<>(buildings);
        units = new EnumMap<>(units);
        if (buildTimeCurve == null) {
            throw new IllegalArgumentException("Balance config " + version + " needs buildTimeCurve");
        }
        if (battle == null || points == null || abandoned == null || smithy == null || siege == null
                || market == null || conquest == null || npc == null || tribes == null) {
            throw new IllegalArgumentException("Balance config " + version
                    + " needs battle, points, abandoned, smithy, siege, market, conquest, npc and tribes");
        }
        for (UnitType type : UnitType.values()) {
            if (!units.containsKey(type)) {
                throw new IllegalArgumentException("Balance config " + version + " has no unit " + type.key());
            }
            if (units.get(type).research() == null) {
                throw new IllegalArgumentException("Balance config " + version + " has no research for " + type.key());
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

    /**
     * The same balance with a world's cost and storage multipliers applied: building costs times
     * {@code buildCost}, unit costs times {@code unitCost}, Storehouse capacity times {@code storage}.
     * All 1 returns this config unchanged.
     */
    public GameConfig scaled(double buildCost, double unitCost, double storage) {
        if (buildCost == 1 && unitCost == 1 && storage == 1) {
            return this;
        }
        Map<BuildingType, BuildingDef> scaledBuildings = new EnumMap<>(BuildingType.class);
        buildings.forEach((type, d) -> {
            Growth capacity = d.capacity();
            if (type == BuildingType.STOREHOUSE && capacity != null) {
                capacity = new Growth(capacity.base() * storage, capacity.factor());
            }
            scaledBuildings.put(type, new BuildingDef(d.maxLevel(), d.baseCost().times(buildCost), d.costFactor(),
                    d.buildTime(), d.population(), d.requires(), d.production(), capacity));
        });
        Map<UnitType, UnitDef> scaledUnits = new EnumMap<>(UnitType.class);
        units.forEach((type, u) -> scaledUnits.put(type, new UnitDef(u.building(), u.requiredLevel(),
                u.cost().times(unitCost).round(), u.population(), u.recruitSeconds(), u.unitClass(), u.attack(),
                u.defenseInfantry(), u.defenseCavalry(), u.minutesPerTile(), u.carry(), u.research())));
        return new GameConfig(version, startResources, startBuildings, scaledBuildings, keepSpeedupPerLevel, buildTimeCurve,
                buildQueueSize, scaledUnits, recruitSpeedupPerLevel, battle, points, abandoned, smithy, siege, market,
                conquest, npc, tribes);
    }

    /** Cost to upgrade a building to {@code level}; each resource grows by its own factor, rounded to whole units. */
    public Resources upgradeCost(BuildingType type, int level) {
        BuildingDef def = building(type);
        Resources f = def.costFactor();
        int n = level - 1;
        Resources base = def.baseCost();
        return Resources.of(base.timber() * Math.pow(f.timber(), n), base.stone() * Math.pow(f.stone(), n),
                base.ore() * Math.pow(f.ore(), n)).round();
    }

    /** Seconds to upgrade a building to {@code level}; a higher Keep and a faster world shorten it. */
    public long buildSeconds(BuildingType type, int level, int keepLevel, double worldSpeed) {
        Growth time = building(type).buildTime();
        double seconds = time.base() * buildTimeCurve.scale() * Math.pow(time.factor(), buildTimeCurve.exponent(level))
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

    /** Production with a bonus village's extra on each resource. */
    public Resources productionPerHour(Map<BuildingType, Integer> levels, double worldSpeed, BonusDef bonus) {
        Resources base = productionPerHour(levels, worldSpeed);
        return Resources.of(base.timber() * (1 + bonus.timber()), base.stone() * (1 + bonus.stone()),
                base.ore() * (1 + bonus.ore()));
    }

    /** Maximum amount of each resource the village can store. */
    public double storageCapacity(Map<BuildingType, Integer> levels) {
        return storageCapacity(levels, BonusDef.NONE);
    }

    public double storageCapacity(Map<BuildingType, Integer> levels, BonusDef bonus) {
        return Math.round(building(BuildingType.STOREHOUSE).capacity().at(levelOf(levels, BuildingType.STOREHOUSE))
                * (1 + bonus.storage()));
    }

    /** Population the village can support. */
    public long populationCap(Map<BuildingType, Integer> levels) {
        return populationCap(levels, BonusDef.NONE);
    }

    public long populationCap(Map<BuildingType, Integer> levels, BonusDef bonus) {
        return Math.round(building(BuildingType.GRANARY).capacity().at(levelOf(levels, BuildingType.GRANARY))
                * (1 + bonus.population()));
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
        return recruitMillisPerUnit(type, buildingLevel, worldSpeed, BonusDef.NONE);
    }

    /** With a recruiting bonus the same time trains {@code 1 + recruit} times as many units. */
    public long recruitMillisPerUnit(UnitType type, int buildingLevel, double worldSpeed, BonusDef bonus) {
        worldSpeed = worldSpeed * (1 + bonus.recruit());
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
                case KEEP, BARRACKS, STABLES, SMITHY, WORKSHOP, MANOR -> 100;
                default -> 0;
            };
        }
        return switch (type) {
            case KEEP -> 100 * Math.pow(1 - keepSpeedupPerLevel, level);
            case SAWMILL, QUARRY, MINE -> building(type).production().at(level) * worldSpeed;
            case STOREHOUSE, GRANARY -> Math.round(building(type).capacity().at(level));
            case BARRACKS, STABLES, WORKSHOP, MANOR -> 100 * Math.pow(1 - recruitSpeedupPerLevel, level - 1);
            case RAMPART -> 100 * battle.rampartDefensePerLevel() * level;
            case SMITHY -> 100 * Math.pow(1 - smithy.speedupPerLevel(), level - 1);
            case MARKET -> merchants(level);
        };
    }

    public static String effectKey(BuildingType type) {
        return switch (type) {
            case KEEP -> "build_time_percent";
            case SAWMILL, QUARRY, MINE -> "production_per_hour";
            case STOREHOUSE -> "storage_capacity";
            case GRANARY -> "population_cap";
            case BARRACKS, STABLES, WORKSHOP, MANOR -> "training_time_percent";
            case RAMPART -> "defense_bonus_percent";
            case SMITHY -> "research_time_percent";
            case MARKET -> "merchants";
        };
    }

    /** Highest Smithy tech level of a unit. */
    public int maxTechLevel(UnitType type) {
        Integer own = unit(type).research().maxLevel();
        return own != null ? own : smithy.maxTechLevel();
    }

    // ---- Manor ----

    /** Resources for minting {@code count} gold crowns on a world with crown cost multiplier {@code factor}. */
    public Resources crownCost(int count, double factor) {
        return conquest.crownCost().times(count * factor);
    }

    // ---- Market ----

    /** Merchants a village has at a Market level. */
    public int merchants(int marketLevel) {
        if (marketLevel <= 0) {
            return 0;
        }
        return (int) Math.round(marketLevel * market.merchantsBase() * Math.pow(market.merchantGrowth(), marketLevel - 1));
    }

    /** Merchants needed to carry an amount of resources. */
    public int merchantsFor(double amount) {
        return (int) Math.ceil(amount / market.carryPerMerchant());
    }

    /** Seconds merchants need for a distance. */
    public long tradeSeconds(double distance, double worldPace) {
        return Math.max(1, Math.round(distance * market.minutesPerTile() * 60 / worldPace));
    }

    // ---- Smithy: research and unit upgrades ----

    /** Tech level a unit has without any research: 1 for units known from the start, else 0. */
    public int baseTechLevel(UnitType type) {
        return unit(type).research().smithyLevel() == 0 ? 1 : 0;
    }

    /** A village's tech level for a unit: what it researched, or the base level. */
    public int techLevel(UnitType type, Map<UnitType, Integer> researched) {
        return Math.max(baseTechLevel(type), researched.getOrDefault(type, 0));
    }

    /** Smithy level needed to reach a tech level. */
    public int smithyLevelFor(UnitType type, int techLevel) {
        return Math.max(1, unit(type).research().smithyLevel() + (techLevel - 1) * smithy.smithyLevelStep());
    }

    public Resources researchCost(UnitType type, int techLevel) {
        return unit(type).research().cost().times(Math.pow(smithy.costFactor(), techLevel - 1)).floor();
    }

    /** Seconds to reach a tech level; a higher Smithy and a faster world shorten it. */
    public long researchSeconds(UnitType type, int techLevel, int smithyLevel, double worldPace) {
        double seconds = unit(type).research().seconds()
                * Math.pow(smithy.timeFactor(), techLevel - 1)
                * Math.pow(1 - smithy.speedupPerLevel(), Math.max(0, smithyLevel - 1))
                / worldPace;
        return Math.max(1, Math.round(seconds));
    }

    /** Attack and defense multiplier of a unit at a tech level (levels 0 and 1 fight with base stats). */
    public double techMultiplier(int techLevel) {
        return 1 + smithy.bonusPerLevel() * Math.max(0, techLevel - 1);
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
