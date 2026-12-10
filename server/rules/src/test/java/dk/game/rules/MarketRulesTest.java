package dk.game.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MarketRulesTest {

    private final GameConfig config = GameConfig.loadDefault();

    @Test
    void merchantsGrowWithTheMarketAndCarryAThousandEach() {
        assertThat(config.merchants(0)).isZero();
        assertThat(config.merchants(1)).isEqualTo(1);
        assertThat(config.merchants(10)).isEqualTo(17);
        assertThat(config.merchantsFor(1000)).isEqualTo(1);
        assertThat(config.merchantsFor(1001)).isEqualTo(2);
        // 6 minutes a tile, twice as fast on a pace 2 world.
        assertThat(config.tradeSeconds(10, 1)).isEqualTo(3600);
        assertThat(config.tradeSeconds(10, 2)).isEqualTo(1800);
    }
}
