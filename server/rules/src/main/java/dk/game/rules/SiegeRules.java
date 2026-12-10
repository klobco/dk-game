package dk.game.rules;

/**
 * Siege engines. Rams weaken the Rampart for the fight and, if the attack wins, tear down levels with the
 * rams that survived. Trebuchets that survive a won attack knock levels off one chosen building. A
 * building never drops below the level every village starts with (Keep 1, resource buildings 1, ...).
 */
public final class SiegeRules {

    private SiegeRules() {
    }

    /** Rampart level the defenders fight with. */
    public static int rampartInBattle(GameConfig config, int rampartLevel, long rams) {
        int per = config.siege().ramsPerRampartLevelInBattle();
        return (int) Math.max(0, rampartLevel - (per > 0 ? rams / per : 0));
    }

    /** Rampart level after a won attack with {@code survivingRams}. */
    public static int rampartAfter(GameConfig config, int rampartLevel, long survivingRams) {
        return damaged(config, BuildingType.RAMPART, rampartLevel, survivingRams, config.siege().ramsPerRampartLevelDamage());
    }

    /** Level of the targeted building after a won attack with {@code survivingTrebuchets}. */
    public static int buildingAfter(GameConfig config, BuildingType target, int level, long survivingTrebuchets) {
        return damaged(config, target, level, survivingTrebuchets, config.siege().trebuchetsPerLevel());
    }

    private static int damaged(GameConfig config, BuildingType type, int level, long engines, int perLevel) {
        if (perLevel <= 0 || engines <= 0) {
            return level;
        }
        int floor = Math.min(level, config.startBuildings().getOrDefault(type, 0));
        return (int) Math.max(floor, level - engines / perLevel);
    }
}
