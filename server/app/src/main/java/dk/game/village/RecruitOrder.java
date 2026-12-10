package dk.game.village;

import dk.game.rules.BuildingType;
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
import java.time.Duration;
import java.time.Instant;

/**
 * A batch of units in training. Units finish one at a time, every {@code perUnitMillis}, and can be used as
 * soon as each one is ready: 100 units of 1 minute give 9 units after 9 minutes, not 100 after 100 minutes.
 */
@Entity
@Table(name = "recruit_orders")
public class RecruitOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "village_id", nullable = false)
    private long villageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BuildingType building;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UnitType unit;

    @Column(nullable = false)
    private int count;

    /** Units already moved into the village. */
    @Column(nullable = false)
    private int done;

    @Column(name = "per_unit_millis", nullable = false)
    private long perUnitMillis;

    /** Cost of one unit when ordered, so a cancel refunds exactly that. */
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

    protected RecruitOrder() {
    }

    public RecruitOrder(long villageId, BuildingType building, UnitType unit, int count, long perUnitMillis,
                        Resources unitCost, Instant startsAt, Instant createdAt) {
        this.villageId = villageId;
        this.building = building;
        this.unit = unit;
        this.count = count;
        this.perUnitMillis = perUnitMillis;
        this.timber = unitCost.timber();
        this.stone = unitCost.stone();
        this.ore = unitCost.ore();
        this.startsAt = startsAt;
        this.finishesAt = startsAt.plusMillis(perUnitMillis * count);
        this.createdAt = createdAt;
    }

    /** How many units of this batch are ready at {@code at}. */
    public int finishedAt(Instant at) {
        if (!at.isAfter(startsAt)) {
            return 0;
        }
        long elapsed = Duration.between(startsAt, at).toMillis();
        return (int) Math.min(count, elapsed / perUnitMillis);
    }

    /** Marks units as moved home and returns how many were new since the last call. */
    public int collect(Instant at) {
        int finished = finishedAt(at);
        int fresh = finished - done;
        done = finished;
        return Math.max(0, fresh);
    }

    public boolean isComplete() {
        return done >= count;
    }

    public int remaining() {
        return count - done;
    }

    public Long getId() {
        return id;
    }

    public BuildingType getBuilding() {
        return building;
    }

    public UnitType getUnit() {
        return unit;
    }

    public int getCount() {
        return count;
    }

    public int getDone() {
        return done;
    }

    public long getPerUnitMillis() {
        return perUnitMillis;
    }

    public Resources getUnitCost() {
        return new Resources(timber, stone, ore);
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getFinishesAt() {
        return finishesAt;
    }
}
