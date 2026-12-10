package dk.game.rules;

/**
 * Balance values for battles.
 *
 * @param lossExponent           how steeply the winner's losses fall as its advantage grows (1.5 = classic)
 * @param rampartDefensePerLevel each Rampart level adds this share to the defenders' strength (0.05 = +5%)
 * @param rampartBaseDefense     defense the Rampart itself adds per level, so an empty village is not free
 */
public record BattleSettings(double lossExponent, double rampartDefensePerLevel, double rampartBaseDefense) {
}
