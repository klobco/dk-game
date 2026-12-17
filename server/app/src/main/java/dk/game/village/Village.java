package dk.game.village;

import dk.game.rules.BonusDef;
import dk.game.rules.BuildingType;
import dk.game.rules.ConquestRules;
import dk.game.rules.GameConfig;
import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * A village on the map. Resources are stored with the time they were last brought up to date;
 * {@link VillageService} adds production since then whenever the village is read or changed.
 */
@Entity
@Table(name = "villages")
public class Village {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    /** Null for abandoned villages. */
    @Column(name = "player_id")
    private Long playerId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int x;

    @Column(nullable = false)
    private int y;

    @Column(nullable = false)
    private double timber;

    @Column(nullable = false)
    private double stone;

    @Column(nullable = false)
    private double ore;

    @Column(name = "resources_at", nullable = false)
    private Instant resourcesAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Allegiance as of {@code allegianceAt} (null: unchanged since founding, so 100). */
    @Column(nullable = false)
    private double allegiance = 100;

    @Column(name = "allegiance_at")
    private Instant allegianceAt;

    /** Ranking points, kept in step with building levels. */
    @Column(nullable = false)
    private long points;

    /** Bonus key of a bonus village (see {@code npc.bonuses}); null for ordinary villages. */
    @Column
    private String bonus;

    /** When a village without an owner grows its next building level; null when it no longer grows. */
    @Column(name = "grows_at")
    private Instant growsAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "village_buildings", joinColumns = @JoinColumn(name = "village_id"))
    @MapKeyColumn(name = "building")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "level", nullable = false)
    private Map<BuildingType, Integer> buildings = new HashMap<>();

    /** Units at home, trained here. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "village_units", joinColumns = @JoinColumn(name = "village_id"))
    @MapKeyColumn(name = "unit")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "count", nullable = false)
    private Map<UnitType, Long> units = new HashMap<>();

    /** Smithy tech levels researched here; units known from the start have no entry until upgraded. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "village_techs", joinColumns = @JoinColumn(name = "village_id"))
    @MapKeyColumn(name = "unit")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "level", nullable = false)
    private Map<UnitType, Integer> techs = new HashMap<>();

    protected Village() {
    }

    public Village(long worldId, Long playerId, String name, int x, int y,
                   Resources resources, Map<BuildingType, Integer> buildings, Instant now) {
        this.worldId = worldId;
        this.playerId = playerId;
        this.name = name;
        this.x = x;
        this.y = y;
        setResources(resources, now);
        this.buildings = new HashMap<>(buildings);
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getWorldId() {
        return worldId;
    }

    public Long getPlayerId() {
        return playerId;
    }

    public String getName() {
        return name;
    }

    /** Sets an already checked name ({@link VillageNames#normalize}). */
    public void rename(String name) {
        this.name = name;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public Resources getResources() {
        return new Resources(timber, stone, ore);
    }

    public Instant getResourcesAt() {
        return resourcesAt;
    }

    public void setResources(Resources resources, Instant at) {
        this.timber = resources.timber();
        this.stone = resources.stone();
        this.ore = resources.ore();
        this.resourcesAt = at;
    }

    public Map<BuildingType, Integer> getBuildings() {
        EnumMap<BuildingType, Integer> copy = new EnumMap<>(BuildingType.class);
        copy.putAll(buildings);
        return copy;
    }

    public void setLevel(BuildingType type, int level) {
        buildings.put(type, level);
    }

    public int level(BuildingType type) {
        return buildings.getOrDefault(type, 0);
    }

    public Map<UnitType, Integer> getTechs() {
        return Collections.unmodifiableMap(techs);
    }

    public void setTech(UnitType type, int level) {
        techs.put(type, level);
    }

    public Map<UnitType, Long> getUnits() {
        EnumMap<UnitType, Long> copy = new EnumMap<>(UnitType.class);
        copy.putAll(units);
        return copy;
    }

    public long units(UnitType type) {
        return units.getOrDefault(type, 0L);
    }

    public void addUnits(UnitType type, long count) {
        long total = units(type) + count;
        if (total < 0) {
            throw new IllegalStateException("Negative unit count for " + type);
        }
        if (total == 0) {
            units.remove(type);
        } else {
            units.put(type, total);
        }
    }

    public long getPoints() {
        return points;
    }

    public void setPoints(long points) {
        this.points = points;
    }

    /** Allegiance at {@code at}, regained since it last changed. */
    public double allegiance(GameConfig config, Instant at, double worldPace) {
        if (allegianceAt == null) {
            return allegiance;
        }
        return ConquestRules.allegianceAfter(config, allegiance, Duration.between(allegianceAt, at), worldPace);
    }

    public void setAllegiance(double value, Instant at) {
        this.allegiance = value;
        this.allegianceAt = at;
    }

    /** Hands the village to another player (or none). */
    public void setPlayerId(Long playerId) {
        this.playerId = playerId;
    }

    public boolean isAbandoned() {
        return playerId == null;
    }

    public String getBonus() {
        return bonus;
    }

    public void setBonus(String bonus) {
        this.bonus = bonus;
    }

    /** The bonus this village gives (none for ordinary villages). */
    public BonusDef bonusDef(GameConfig config) {
        return config.npc().bonus(bonus);
    }

    public Instant getGrowsAt() {
        return growsAt;
    }

    public void setGrowsAt(Instant growsAt) {
        this.growsAt = growsAt;
    }
}
