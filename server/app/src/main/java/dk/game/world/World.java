package dk.game.world;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One game world (server). Each pins a balance config version and has its own speed and map. */
@Entity
@Table(name = "worlds")
public class World {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private double speed;

    @Column(name = "unit_speed", nullable = false)
    private double unitSpeed = 1;

    @Column(name = "recruit_speed", nullable = false)
    private double recruitSpeed = 1;

    @Column(name = "build_speed", nullable = false)
    private double buildSpeed = 1;

    @Column(name = "production_speed", nullable = false)
    private double productionSpeed = 1;

    @Column(name = "trader_speed", nullable = false)
    private double traderSpeed = 1;

    @Column(name = "research_speed", nullable = false)
    private double researchSpeed = 1;

    @Column(name = "allegiance_speed", nullable = false)
    private double allegianceSpeed = 1;

    /** Multiplier on the resources a gold crown costs (not tied to the world speed). */
    @Column(name = "crown_cost", nullable = false)
    private double crownCost = 1;

    /** Multiplier on building upgrade costs. */
    @Column(name = "build_cost", nullable = false)
    private double buildCost = 1;

    /** Multiplier on unit recruiting costs. */
    @Column(name = "unit_cost", nullable = false)
    private double unitCost = 1;

    /** Multiplier on the Storehouse capacity. */
    @Column(name = "storage_capacity", nullable = false)
    private double storageCapacity = 1;

    @Column(name = "beginner_protection_hours", nullable = false)
    private int beginnerProtectionHours = 72;

    @Column(name = "map_size", nullable = false)
    private int mapSize;

    @Column(name = "config_version", nullable = false)
    private String configVersion;

    @Column(name = "open_for_join", nullable = false)
    private boolean openForJoin;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "barbarian_density", nullable = false)
    private double barbarianDensity = 0.4;

    @Column(name = "bonus_density", nullable = false)
    private double bonusDensity = 0.08;

    /** Multiplier on the NPC growth schedule of the balance data (2 = grows twice as often). */
    @Column(name = "npc_growth_speed", nullable = false)
    private double npcGrowthSpeed = 1;

    @Column(name = "npc_max_points", nullable = false)
    private int npcMaxPoints = 2500;

    /** Set once the world has ended and its game data was deleted ({@code DataRetention}). */
    @Column(name = "purged_at", insertable = false, updatable = false)
    private Instant purgedAt;

    protected World() {
    }

    public World(WorldSettings settings) {
        apply(settings);
    }

    /** Takes over an admin's settings. The map size and balance version are fixed once a world has villages. */
    public void apply(WorldSettings s) {
        this.name = s.name();
        this.speed = s.speed();
        this.unitSpeed = s.unitSpeed();
        this.recruitSpeed = s.recruitSpeed();
        this.buildSpeed = s.buildSpeed();
        this.productionSpeed = s.productionSpeed();
        this.traderSpeed = s.traderSpeed();
        this.researchSpeed = s.researchSpeed();
        this.allegianceSpeed = s.allegianceSpeed();
        this.crownCost = s.crownCost();
        this.buildCost = s.buildCost();
        this.unitCost = s.unitCost();
        this.storageCapacity = s.storageCapacity();
        this.beginnerProtectionHours = s.beginnerProtectionHours();
        this.mapSize = s.mapSize();
        this.configVersion = s.configVersion();
        this.openForJoin = s.openForJoin();
        this.startsAt = s.startsAt();
        this.endsAt = s.endsAt();
        this.barbarianDensity = s.barbarianDensity();
        this.bonusDensity = s.bonusDensity();
        this.npcGrowthSpeed = s.npcGrowthSpeed();
        this.npcMaxPoints = s.npcMaxPoints();
    }

    public WorldSettings settings() {
        return new WorldSettings(name, speed, unitSpeed, recruitSpeed, buildSpeed, productionSpeed, traderSpeed,
                researchSpeed, allegianceSpeed, crownCost, buildCost, unitCost, storageCapacity, beginnerProtectionHours, mapSize, configVersion,
                openForJoin, startsAt, endsAt, barbarianDensity, bonusDensity, npcGrowthSpeed, npcMaxPoints);
    }

    /** Time from a growth step at {@code at} of a village without an owner to its next one. */
    public java.time.Duration npcGrowthInterval(dk.game.rules.NpcSettings npc, Instant at) {
        return dk.game.rules.NpcRules.growthInterval(npc, java.time.Duration.between(startsAt, at), speed,
                npcGrowthSpeed);
    }

    /** True once the end time has passed. */
    public boolean hasEnded(Instant now) {
        return endsAt != null && !endsAt.isAfter(now);
    }

    public Instant getPurgedAt() {
        return purgedAt;
    }

    public double getBarbarianDensity() {
        return barbarianDensity;
    }

    public double getBonusDensity() {
        return bonusDensity;
    }

    public int getNpcMaxPoints() {
        return npcMaxPoints;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getSpeed() {
        return speed;
    }

    // Effective pace of the world: the overall speed times each setting's own multiplier. Game code uses
    // these, never the raw columns, so one admin setting changes exactly one thing.

    /** Multiplier for resource production. */
    public double productionPace() {
        return speed * productionSpeed;
    }

    /** Multiplier for building (higher = faster). */
    public double buildPace() {
        return speed * buildSpeed;
    }

    /** Multiplier for recruiting (higher = faster). */
    public double recruitPace() {
        return speed * recruitSpeed;
    }

    /** Multiplier for army movement on the map (higher = faster). */
    public double unitPace() {
        return speed * unitSpeed;
    }

    /** Multiplier for Smithy research (higher = faster). */
    public double researchPace() {
        return speed * researchSpeed;
    }

    public double getResearchSpeed() {
        return researchSpeed;
    }

    /** Multiplier for merchants of the market (higher = faster). */
    /** How fast villages regain allegiance. */
    public double allegiancePace() {
        return speed * allegianceSpeed;
    }

    public double getBuildCost() {
        return buildCost;
    }

    public double getUnitCost() {
        return unitCost;
    }

    public double getStorageCapacity() {
        return storageCapacity;
    }

    public double crownCostFactor() {
        return crownCost;
    }

    public double traderPace() {
        return speed * traderSpeed;
    }

    public java.time.Duration beginnerProtection() {
        return java.time.Duration.ofHours(beginnerProtectionHours);
    }

    public double getUnitSpeed() {
        return unitSpeed;
    }

    public double getRecruitSpeed() {
        return recruitSpeed;
    }

    public double getBuildSpeed() {
        return buildSpeed;
    }

    public double getProductionSpeed() {
        return productionSpeed;
    }

    public double getTraderSpeed() {
        return traderSpeed;
    }

    public int getBeginnerProtectionHours() {
        return beginnerProtectionHours;
    }

    public int getMapSize() {
        return mapSize;
    }

    public String getConfigVersion() {
        return configVersion;
    }

    public boolean isOpenForJoin() {
        return openForJoin;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }
}
