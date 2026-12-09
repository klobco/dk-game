package dk.game.config;

import dk.game.rules.GameConfig;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GameBeans {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    RandomGenerator random() {
        return new SecureRandom();
    }

    /** Balance configs by version. Each world pins one version so balance changes never hit a running world by surprise. */
    @Bean
    BalanceConfigs balanceConfigs() {
        GameConfig def = GameConfig.loadDefault();
        return new BalanceConfigs(Map.of(def.version(), def));
    }
}
