package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class AllegianceRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void allegianceComesBackSlowlyUpToAHundred() {
        assertThat(ConquestRules.allegianceAfter(config, 25, Duration.ofHours(10), 1)).isEqualTo(35);
        assertThat(ConquestRules.allegianceAfter(config, 25, Duration.ofHours(10), 2)).isEqualTo(45);
        assertThat(ConquestRules.allegianceAfter(config, 95, Duration.ofHours(10), 1)).isEqualTo(100);
    }

    @Test
    void eachEnvoyTakesBetweenTwentyAndThirtyFive() {
        assertThat(ConquestRules.drop(config, 1, () -> 0)).isEqualTo(20);
        assertThat(ConquestRules.drop(config, 2, () -> 0.5)).isEqualTo(55);
        assertThat(ConquestRules.drop(config, 0, () -> 0.5)).isZero();
    }
}
