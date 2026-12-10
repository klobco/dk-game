package dk.game.rules;

import java.util.EnumMap;
import java.util.Map;

/**
 * Resolves one fight between an attacking group and everything defending a village.
 *
 * <p>Attack strength is split into infantry and cavalry. Each defender meets that mix with its matching
 * defense values, so pikemen are strong when cavalry attacks and weak against infantry. The Rampart
 * multiplies the defense. Smithy upgrades multiply each unit's attack and defense by
 * {@link GameConfig#techMultiplier(int)}. The stronger side wins; the winner loses {@code (weaker / stronger) ^ exponent}
 * of its units, the loser loses everything.
 */
public final class BattleRules {

    private BattleRules() {
    }

    /**
     * Outcome of a fight. The loss ratios (1 for the loser) let callers split defender losses between the
     * village's own troops and support from other villages.
     */
    public record Result(boolean attackerWon, double attack, double defense,
                         double attackerLossRatio, double defenderLossRatio,
                         Map<UnitType, Long> attackerLosses, Map<UnitType, Long> defenderLosses) {
    }

    /** A fight with no Smithy research on either side. */
    public static Result fight(GameConfig config, Map<UnitType, Long> attackers, Map<UnitType, Long> defenders,
                               int rampartLevel) {
        return fight(config, attackers, defenders, rampartLevel, Map.of(), Map.of());
    }

    /**
     * @param attackerTech tech levels researched in the attacking village
     * @param defenderTech tech levels researched in the defending village; support troops fight with them too
     */
    public static Result fight(GameConfig config, Map<UnitType, Long> attackers, Map<UnitType, Long> defenders,
                               int rampartLevel, Map<UnitType, Integer> attackerTech,
                               Map<UnitType, Integer> defenderTech) {
        double infantryAttack = 0;
        double cavalryAttack = 0;
        for (Map.Entry<UnitType, Long> e : attackers.entrySet()) {
            UnitDef def = config.unit(e.getKey());
            double strength = def.attack() * config.techMultiplier(config.techLevel(e.getKey(), attackerTech))
                    * e.getValue();
            if (def.unitClass() == UnitClass.CAVALRY) {
                cavalryAttack += strength;
            } else {
                infantryAttack += strength;
            }
        }
        double attack = infantryAttack + cavalryAttack;
        double infantryShare = attack > 0 ? infantryAttack / attack : 1;

        BattleSettings settings = config.battle();
        double defense = settings.rampartBaseDefense() * rampartLevel;
        for (Map.Entry<UnitType, Long> e : defenders.entrySet()) {
            UnitDef def = config.unit(e.getKey());
            double perUnit = def.defenseInfantry() * infantryShare + def.defenseCavalry() * (1 - infantryShare);
            defense += perUnit * config.techMultiplier(config.techLevel(e.getKey(), defenderTech)) * e.getValue();
        }
        defense *= 1 + settings.rampartDefensePerLevel() * rampartLevel;

        boolean attackerWon = attack > defense;
        double winnerLossRatio;
        if (attack == 0 && defense == 0) {
            winnerLossRatio = 0;
        } else if (attackerWon) {
            winnerLossRatio = Math.pow(defense / attack, settings.lossExponent());
        } else {
            winnerLossRatio = Math.pow(attack / defense, settings.lossExponent());
        }
        double attackerRatio = attackerWon ? winnerLossRatio : 1;
        double defenderRatio = attackerWon ? 1 : winnerLossRatio;
        return new Result(attackerWon, attack, defense, attackerRatio, defenderRatio,
                losses(attackers, attackerRatio), losses(defenders, defenderRatio));
    }

    /** Units lost from a group at the given ratio, rounded to whole units. */
    public static Map<UnitType, Long> losses(Map<UnitType, Long> units, double ratio) {
        Map<UnitType, Long> lost = new EnumMap<>(UnitType.class);
        units.forEach((type, count) -> lost.put(type, Math.min(count, Math.round(count * ratio))));
        return lost;
    }
}
