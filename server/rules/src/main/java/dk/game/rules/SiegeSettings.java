package dk.game.rules;

/**
 * What rams and trebuchets do.
 *
 * @param ramsPerRampartLevelInBattle rams needed to take one Rampart level off for the fight itself
 * @param ramsPerRampartLevelDamage   surviving rams needed to tear down one Rampart level after a won attack
 * @param trebuchetsPerLevel          surviving trebuchets needed to knock one level off the targeted building
 */
public record SiegeSettings(int ramsPerRampartLevelInBattle, int ramsPerRampartLevelDamage, int trebuchetsPerLevel) {
}
