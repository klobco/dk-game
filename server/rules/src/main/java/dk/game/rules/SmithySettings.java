package dk.game.rules;

/**
 * Smithy research and unit upgrades. Tech level 0 = not researched, 1 = researched with base stats, each
 * level above adds {@code bonusPerLevel} to the unit's attack and defense.
 *
 * @param maxTechLevel    highest tech level
 * @param bonusPerLevel   attack and defense bonus per level above 1 (0.1 = +10 %)
 * @param costFactor      each level costs this much more than the one before
 * @param timeFactor      each level takes this much longer than the one before
 * @param smithyLevelStep Smithy levels needed per tech level above the research level
 * @param speedupPerLevel each Smithy level above 1 shortens research by this share
 */
public record SmithySettings(int maxTechLevel, double bonusPerLevel, double costFactor, double timeFactor,
                             int smithyLevelStep, double speedupPerLevel) {
}
