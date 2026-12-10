package dk.game.world;

import dk.game.village.VillageRepository;
import java.util.Optional;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/**
 * Picks the tile for a new player's first village. New players start on a ring around the map centre
 * that grows with the number of villages, so the world fills from the middle outward.
 */
@Component
public class SpawnLocator {

    private static final int ATTEMPTS_PER_RING = 25;
    private static final int MAX_RINGS = 40;

    private final VillageRepository villages;
    private final RandomGenerator random;

    public SpawnLocator(VillageRepository villages, RandomGenerator random) {
        this.villages = villages;
        this.random = random;
    }

    public Tile find(World world) {
        int size = world.getMapSize();
        double centre = (size - 1) / 2.0;
        // The frontier grows with the players' villages (each newcomer used to bring two abandoned ones, hence x3);
        // barbarian and bonus villages scattered over the whole map don't push it outward.
        double radius = 4 + 1.5 * Math.sqrt(3.0 * villages.countByWorldIdAndPlayerIdIsNotNull(world.getId()));
        for (int ring = 0; ring < MAX_RINGS; ring++) {
            for (int attempt = 0; attempt < ATTEMPTS_PER_RING; attempt++) {
                double angle = random.nextDouble(0, 2 * Math.PI);
                double r = Math.max(0, radius + random.nextDouble(-3, 3));
                int x = clamp((int) Math.round(centre + r * Math.cos(angle)), size);
                int y = clamp((int) Math.round(centre + r * Math.sin(angle)), size);
                if (!villages.existsByWorldIdAndXAndY(world.getId(), x, y)) {
                    return new Tile(x, y);
                }
            }
            radius += 3;
        }
        throw new IllegalStateException("World " + world.getId() + " has no free tile near its frontier");
    }

    /** A free tile between {@code min} and {@code max} tiles from {@code around}, if one is found quickly. */
    public Optional<Tile> near(World world, Tile around, int min, int max) {
        int size = world.getMapSize();
        for (int attempt = 0; attempt < ATTEMPTS_PER_RING * 2; attempt++) {
            double angle = random.nextDouble(0, 2 * Math.PI);
            double r = random.nextDouble(min, max + 1e-9);
            int x = (int) Math.round(around.x() + r * Math.cos(angle));
            int y = (int) Math.round(around.y() + r * Math.sin(angle));
            if (x < 0 || y < 0 || x >= size || y >= size || (x == around.x() && y == around.y())) {
                continue;
            }
            if (!villages.existsByWorldIdAndXAndY(world.getId(), x, y)) {
                return Optional.of(new Tile(x, y));
            }
        }
        return Optional.empty();
    }

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }

    public record Tile(int x, int y) {
    }
}
