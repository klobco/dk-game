package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SiegeRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void ramsWeakenTheRampartForTheFightAndTearItDownAfterAWin() {
        assertThat(SiegeRules.rampartInBattle(config, 10, 3)).isEqualTo(10);
        assertThat(SiegeRules.rampartInBattle(config, 10, 20)).isEqualTo(5);
        assertThat(SiegeRules.rampartInBattle(config, 3, 100)).isZero();
        assertThat(SiegeRules.rampartAfter(config, 10, 16)).isEqualTo(8);
        assertThat(SiegeRules.rampartAfter(config, 10, 0)).isEqualTo(10);
    }

    @Test
    void trebuchetsNeverTakeABuildingBelowItsStartLevel() {
        assertThat(SiegeRules.buildingAfter(config, BuildingType.BARRACKS, 5, 12)).isEqualTo(3);
        assertThat(SiegeRules.buildingAfter(config, BuildingType.BARRACKS, 1, 60)).isZero();
        assertThat(SiegeRules.buildingAfter(config, BuildingType.KEEP, 3, 60)).isEqualTo(1);
        assertThat(SiegeRules.buildingAfter(config, BuildingType.SAWMILL, 1, 60)).isEqualTo(1);
    }
}
