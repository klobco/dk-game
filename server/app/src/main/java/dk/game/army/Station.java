package dk.game.army;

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
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Support troops from {@code homeVillageId} standing in {@code hostVillageId} and defending it. */
@Entity
@Table(name = "stations")
public class Station {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "host_village_id", nullable = false)
    private long hostVillageId;

    @Column(name = "home_village_id", nullable = false)
    private long homeVillageId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "station_units", joinColumns = @JoinColumn(name = "station_id"))
    @MapKeyColumn(name = "unit")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "count", nullable = false)
    private Map<UnitType, Long> units = new HashMap<>();

    protected Station() {
    }

    public Station(long hostVillageId, long homeVillageId, Instant createdAt) {
        this.hostVillageId = hostVillageId;
        this.homeVillageId = homeVillageId;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public long getHostVillageId() {
        return hostVillageId;
    }

    public long getHomeVillageId() {
        return homeVillageId;
    }

    public Map<UnitType, Long> getUnits() {
        EnumMap<UnitType, Long> copy = new EnumMap<>(UnitType.class);
        copy.putAll(units);
        return copy;
    }

    public void add(Map<UnitType, Long> more) {
        more.forEach((type, count) -> units.merge(type, count, Long::sum));
        units.values().removeIf(c -> c <= 0);
    }

    public void lose(Map<UnitType, Long> lost) {
        lost.forEach((type, count) -> units.merge(type, -count, Long::sum));
        units.values().removeIf(c -> c <= 0);
    }

    public boolean isEmpty() {
        return units.isEmpty();
    }
}
