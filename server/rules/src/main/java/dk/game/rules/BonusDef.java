package dk.game.rules;

/**
 * What a bonus village gives its owner, as fractions on top of the normal value (1.0 = +100%, 0.3 = +30%).
 * Missing entries in the balance JSON are 0.
 *
 * @param timber     extra wood production
 * @param stone      extra clay production
 * @param ore        extra iron production
 * @param storage    extra storage capacity
 * @param population extra population capacity
 * @param recruit    faster recruiting (0.33 = 33% more units in the same time)
 */
public record BonusDef(Double timber, Double stone, Double ore, Double storage, Double population, Double recruit) {

    public BonusDef {
        timber = timber == null ? 0 : timber;
        stone = stone == null ? 0 : stone;
        ore = ore == null ? 0 : ore;
        storage = storage == null ? 0 : storage;
        population = population == null ? 0 : population;
        recruit = recruit == null ? 0 : recruit;
    }

    public static final BonusDef NONE = new BonusDef(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
}
