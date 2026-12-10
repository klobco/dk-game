package dk.game.rules;

import java.util.Locale;

/** Every unit type. The key is used in config files, the API and image keys ({@code unit.<key>}). */
public enum UnitType {
    SHIELDBEARER,
    PIKEMAN,
    MARAUDER,
    SCOUT,
    OUTRIDER,
    WARDEN,
    RAM,
    TREBUCHET,
    ENVOY;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static UnitType fromKey(String key) {
        return valueOf(key.toUpperCase(Locale.ROOT));
    }
}
