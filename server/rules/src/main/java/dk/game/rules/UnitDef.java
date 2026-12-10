package dk.game.rules;

/**
 * Balance values for one unit type.
 *
 * @param building        where it is trained (Barracks or Stables)
 * @param requiredLevel   level that building needs before this unit can be trained
 * @param cost            cost of one unit
 * @param population      population one unit uses
 * @param recruitSeconds  training time of one unit at building level 1 and world speed 1
 * @param unitClass       infantry, cavalry or scout, which decides which defense value it meets
 * @param attack          attack strength
 * @param defenseInfantry defense against infantry
 * @param defenseCavalry  defense against cavalry
 * @param minutesPerTile  travel speed at world speed 1
 * @param carry           resources one unit can carry home from a raid
 * @param research        how the Smithy researches and upgrades it
 */
public record UnitDef(
        BuildingType building,
        int requiredLevel,
        Resources cost,
        int population,
        double recruitSeconds,
        UnitClass unitClass,
        int attack,
        int defenseInfantry,
        int defenseCavalry,
        double minutesPerTile,
        int carry,
        ResearchDef research) {
}
