package dk.game.rules;

import java.util.Locale;

/** Every building a village can have. The key is used in config files, the API and image keys. */
public enum BuildingType {
    KEEP,
    SAWMILL,
    QUARRY,
    MINE,
    STOREHOUSE,
    GRANARY,
    BARRACKS,
    RAMPART,
    STABLES,
    SMITHY,
    WORKSHOP,
    MARKET,
    MANOR;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static BuildingType fromKey(String key) {
        return valueOf(key.toUpperCase(Locale.ROOT));
    }
}
