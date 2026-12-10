package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class SmithyRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void baseUnitsAreKnownOthersNeedResearch() {
        assertThat(config.techLevel(UnitType.SHIELDBEARER, Map.of())).isEqualTo(1);
        assertThat(config.techLevel(UnitType.MARAUDER, Map.of())).isZero();
        assertThat(config.techLevel(UnitType.MARAUDER, Map.of(UnitType.MARAUDER, 2))).isEqualTo(2);
    }

    @Test
    void upgradesNeedMoreSmithyCostMoreAndTakeLonger() {
        // Marauder research needs Smithy 2; each further level 5 more.
        assertThat(config.smithyLevelFor(UnitType.MARAUDER, 1)).isEqualTo(2);
        assertThat(config.smithyLevelFor(UnitType.MARAUDER, 3)).isEqualTo(12);
        assertThat(config.smithyLevelFor(UnitType.SHIELDBEARER, 2)).isEqualTo(5);
        assertThat(config.researchCost(UnitType.MARAUDER, 2)).isEqualTo(Resources.of(1260, 1080, 1080));
        // 3600 s x 1.5 at Smithy 1 and pace 1; Smithy 2 is 4 % faster; pace 2 halves it.
        assertThat(config.researchSeconds(UnitType.MARAUDER, 2, 1, 1)).isEqualTo(5400);
        assertThat(config.researchSeconds(UnitType.MARAUDER, 1, 2, 2)).isEqualTo(Math.round(3600 * 0.96 / 2));
    }

    @Test
    void upgradedUnitsFightHarder() {
        var plain = BattleRules.fight(config, Map.of(UnitType.MARAUDER, 100L), Map.of(UnitType.SHIELDBEARER, 20L), 0);
        var upgraded = BattleRules.fight(config, Map.of(UnitType.MARAUDER, 100L), Map.of(UnitType.SHIELDBEARER, 20L), 0,
                Map.of(UnitType.MARAUDER, 3), Map.of(UnitType.SHIELDBEARER, 2));
        assertThat(upgraded.attack()).isCloseTo(plain.attack() * 1.2, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(upgraded.defense()).isCloseTo(plain.defense() * 1.1, org.assertj.core.data.Offset.offset(1e-6));
    }
}
