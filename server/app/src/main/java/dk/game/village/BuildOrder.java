package dk.game.village;

import dk.game.rules.BuildingType;
import dk.game.rules.Resources;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A building upgrade in a village's build queue. Orders run one after another. */
@Entity
@Table(name = "build_orders")
public class BuildOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "village_id", nullable = false)
    private long villageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BuildingType building;

    @Column(name = "target_level", nullable = false)
    private int targetLevel;

    /** What the order cost, so a cancel refunds exactly that. */
    @Column(nullable = false)
    private double timber;

    @Column(nullable = false)
    private double stone;

    @Column(nullable = false)
    private double ore;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "finishes_at", nullable = false)
    private Instant finishesAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BuildOrder() {
    }

    public BuildOrder(long villageId, BuildingType building, int targetLevel, Resources cost,
                      Instant startsAt, Instant finishesAt, Instant createdAt) {
        this.villageId = villageId;
        this.building = building;
        this.targetLevel = targetLevel;
        this.timber = cost.timber();
        this.stone = cost.stone();
        this.ore = cost.ore();
        this.startsAt = startsAt;
        this.finishesAt = finishesAt;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public long getVillageId() {
        return villageId;
    }

    public BuildingType getBuilding() {
        return building;
    }

    public int getTargetLevel() {
        return targetLevel;
    }

    public Resources getCost() {
        return new Resources(timber, stone, ore);
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getFinishesAt() {
        return finishesAt;
    }
}
