package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConquestRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void theNthEnvoyLocksNCrowns() {
        assertThat(ConquestSettings.crownsLocked(0)).isZero();
        assertThat(ConquestSettings.crownsLocked(1)).isEqualTo(1);
        assertThat(ConquestSettings.crownsLocked(2)).isEqualTo(3);
        assertThat(ConquestSettings.crownsLocked(4)).isEqualTo(10);
    }

    @Test
    void crownsCostResourcesTimesTheWorldMultiplier() {
        assertThat(config.crownCost(1, 1)).isEqualTo(new Resources(28000, 30000, 25000));
        assertThat(config.crownCost(2, 0.5)).isEqualTo(new Resources(28000, 30000, 25000));
    }

    @Test
    void envoysAreNotUpgradedInTheSmithy() {
        assertThat(config.maxTechLevel(UnitType.ENVOY)).isEqualTo(1);
        assertThat(config.baseTechLevel(UnitType.ENVOY)).isEqualTo(1);
        assertThat(config.maxTechLevel(UnitType.SHIELDBEARER)).isEqualTo(3);
    }
}
