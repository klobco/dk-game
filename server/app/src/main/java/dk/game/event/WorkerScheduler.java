package dk.game.event;

import dk.game.retention.DataRetention;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the worker every 250 ms and the data retention every hour. Tests turn it off with game.worker.enabled=false and call the worker directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "game.worker.enabled", havingValue = "true", matchIfMissing = true)
public class WorkerScheduler {

    private final GameWorker worker;
    private final DataRetention retention;

    public WorkerScheduler(GameWorker worker, DataRetention retention) {
        this.worker = worker;
        this.retention = retention;
    }

    /** Old reports and ended worlds: checked every hour (the first time a minute after start). */
    @Scheduled(initialDelayString = "${game.retention.initial-delay-ms:60000}",
            fixedDelayString = "${game.retention.delay-ms:3600000}")
    public void retention() {
        retention.runOnce();
    }

    @Scheduled(fixedDelayString = "${game.worker.delay-ms:250}")
    public void tick() {
        worker.runOnce();
    }
}
