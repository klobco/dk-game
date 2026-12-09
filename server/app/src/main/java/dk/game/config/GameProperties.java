package dk.game.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "game")
public record GameProperties(Duration beginnerProtection) {

    public GameProperties {
        if (beginnerProtection == null) {
            beginnerProtection = Duration.ofDays(3);
        }
    }
}
