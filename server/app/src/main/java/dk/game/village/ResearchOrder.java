package dk.game.village;

import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A Smithy research or upgrade in progress. Its cost is stored so a cancel refunds exactly that. */
@Entity
@Table(name = "research_orders")
public class ResearchOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "village_id", nullable = false)
    private long villageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UnitType unit;

    @Column(name = "target_level", nullable = false)
    private int targetLevel;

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

    protected ResearchOrder() {
    }

    public ResearchOrder(long villageId, UnitType unit, int targetLevel, Resources cost, Instant startsAt,
                         Instant finishesAt) {
        this.villageId = villageId;
        this.unit = unit;
        this.targetLevel = targetLevel;
        this.timber = cost.timber();
        this.stone = cost.stone();
        this.ore = cost.ore();
        this.startsAt = startsAt;
        this.finishesAt = finishesAt;
        this.createdAt = startsAt;
    }

    public Long getId() {
        return id;
    }

    public long getVillageId() {
        return villageId;
    }

    public UnitType getUnit() {
        return unit;
    }

    public int getTargetLevel() {
        return targetLevel;
    }

    public Resources getCost() {
        return Resources.of(timber, stone, ore);
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getFinishesAt() {
        return finishesAt;
    }
}
