package dk.game.config;

import dk.game.rules.GameConfig;
import java.util.Map;

public record BalanceConfigs(Map<String, GameConfig> byVersion) {

    public GameConfig get(String version) {
        GameConfig config = byVersion.get(version);
        if (config == null) {
            throw new IllegalStateException("Unknown balance config version " + version);
        }
        return config;
    }
}
