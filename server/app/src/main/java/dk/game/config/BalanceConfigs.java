package dk.game.config;

import dk.game.rules.GameConfig;
import dk.game.world.World;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public record BalanceConfigs(Map<String, GameConfig> byVersion, Map<String, GameConfig> scaledCache) {

    public BalanceConfigs(Map<String, GameConfig> byVersion) {
        this(byVersion, new ConcurrentHashMap<>());
    }

    /** The balance version as stored, without a world's multipliers. */
    public GameConfig get(String version) {
        GameConfig config = byVersion.get(version);
        if (config == null) {
            throw new IllegalStateException("Unknown balance config version " + version);
        }
        return config;
    }

    /** The world's balance version with its cost and storage multipliers applied. Game code uses this. */
    public GameConfig forWorld(World world) {
        GameConfig base = get(world.getConfigVersion());
        double build = world.getBuildCost();
        double unit = world.getUnitCost();
        double storage = world.getStorageCapacity();
        if (build == 1 && unit == 1 && storage == 1) {
            return base;
        }
        return scaledCache.computeIfAbsent(base.version() + "|" + build + "|" + unit + "|" + storage,
                k -> base.scaled(build, unit, storage));
    }
}
