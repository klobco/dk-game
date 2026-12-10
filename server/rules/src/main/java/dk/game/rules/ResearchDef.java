package dk.game.rules;

/**
 * How a unit is researched in the Smithy.
 *
 * @param smithyLevel Smithy level needed for the research; 0 means the unit is known from the start
 * @param cost        cost of the research (tech level 1); each upgrade costs more by {@code smithy.costFactor}
 * @param seconds     research time at Smithy level 1 and world pace 1; upgrades take longer by {@code smithy.timeFactor}
 */
public record ResearchDef(int smithyLevel, Resources cost, double seconds) {
}
