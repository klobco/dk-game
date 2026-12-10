package dk.game.rules;

/** How a unit attacks; each defender has a separate defense value against infantry and cavalry. */
public enum UnitClass {
    INFANTRY,
    CAVALRY,
    SCOUT,
    /** Rams and trebuchets: attack like infantry, then damage the Rampart or a building. */
    SIEGE
}
