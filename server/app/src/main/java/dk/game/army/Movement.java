package dk.game.army;

import dk.game.rules.BuildingType;
import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Troops on the way. Their population counts in {@code homeVillageId} the whole time. */
@Entity
@Table(name = "movements")
public class Movement {

    public enum Kind {
        ATTACK, SUPPORT, RETURN,
        /** Merchants carrying resources (in the loot fields) to another village. */
        TRADE,
        /** Merchants going home empty after a delivery. */
        TRADE_RETURN;

        public boolean isTrade() {
            return this == TRADE || this == TRADE_RETURN;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    @Column(name = "home_village_id", nullable = false)
    private long homeVillageId;

    @Column(name = "from_village_id", nullable = false)
    private long fromVillageId;

    @Column(name = "to_village_id", nullable = false)
    private long toVillageId;

    @Column(name = "departs_at", nullable = false)
    private Instant departsAt;

    @Column(name = "arrives_at", nullable = false)
    private Instant arrivesAt;

    /** Building surviving trebuchets aim at; null means the Keep. */
    @Enumerated(EnumType.STRING)
    @Column(name = "siege_target")
    private BuildingType siegeTarget;

    /** Merchants on the way (TRADE and TRADE_RETURN only). */
    @Column(nullable = false)
    private int merchants;

    /** Loot carried home (RETURN), or goods delivered (TRADE). */
    @Column(nullable = false)
    private double timber;

    @Column(nullable = false)
    private double stone;

    @Column(nullable = false)
    private double ore;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "movement_units", joinColumns = @JoinColumn(name = "movement_id"))
    @MapKeyColumn(name = "unit")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "count", nullable = false)
    private Map<UnitType, Long> units = new HashMap<>();

    protected Movement() {
    }

    public Movement(long worldId, Kind kind, long homeVillageId, long fromVillageId, long toVillageId,
                    Map<UnitType, Long> units, Resources loot, Instant departsAt, Instant arrivesAt) {
        this.worldId = worldId;
        this.kind = kind;
        this.homeVillageId = homeVillageId;
        this.fromVillageId = fromVillageId;
        this.toVillageId = toVillageId;
        this.units = new HashMap<>(units);
        this.timber = loot.timber();
        this.stone = loot.stone();
        this.ore = loot.ore();
        this.departsAt = departsAt;
        this.arrivesAt = arrivesAt;
        this.createdAt = departsAt;
    }

    public Long getId() {
        return id;
    }

    public long getWorldId() {
        return worldId;
    }

    public Kind getKind() {
        return kind;
    }

    public long getHomeVillageId() {
        return homeVillageId;
    }

    public long getFromVillageId() {
        return fromVillageId;
    }

    public long getToVillageId() {
        return toVillageId;
    }

    public Instant getDepartsAt() {
        return departsAt;
    }

    public BuildingType getSiegeTarget() {
        return siegeTarget == null ? BuildingType.KEEP : siegeTarget;
    }

    public void setSiegeTarget(BuildingType siegeTarget) {
        this.siegeTarget = siegeTarget;
    }

    public int getMerchants() {
        return merchants;
    }

    public void setMerchants(int merchants) {
        this.merchants = merchants;
    }

    public Instant getArrivesAt() {
        return arrivesAt;
    }

    public Resources getLoot() {
        return new Resources(timber, stone, ore);
    }

    public Map<UnitType, Long> getUnits() {
        EnumMap<UnitType, Long> copy = new EnumMap<>(UnitType.class);
        copy.putAll(units);
        return copy;
    }
}
