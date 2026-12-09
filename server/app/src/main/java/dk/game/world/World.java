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

    protected World() {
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
