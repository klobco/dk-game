package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class ResourceCalculatorTest {

    private static final Resources RATE = Resources.of(60, 30, 0);

    @Test
    void producesProportionallyToElapsedTime() {
        Resources after = ResourceCalculator.accumulate(Resources.ZERO, RATE, 1000, Duration.ofMinutes(30));
        assertThat(after).isEqualTo(Resources.of(30, 15, 0));
    }

    @Test
    void stopsAtCapacity() {
        Resources after = ResourceCalculator.accumulate(Resources.of(990, 0, 0), RATE, 1000, Duration.ofHours(1));
        assertThat(after.timber()).isEqualTo(1000);
        assertThat(after.stone()).isEqualTo(30);
    }

    @Test
    void keepsAmountsAlreadyAboveCapacity() {
        Resources after = ResourceCalculator.accumulate(Resources.of(1500, 0, 0), RATE, 1000, Duration.ofHours(1));
        assertThat(after.timber()).isEqualTo(1500);
    }

    @Test
    void ignoresNegativeOrZeroTime() {
        Resources stored = Resources.of(10, 10, 10);
        assertThat(ResourceCalculator.accumulate(stored, RATE, 1000, Duration.ZERO)).isEqualTo(stored);
        assertThat(ResourceCalculator.accumulate(stored, RATE, 1000, Duration.ofSeconds(-5))).isEqualTo(stored);
    }
}
