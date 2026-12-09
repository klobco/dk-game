package dk.game.event;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the worker every 250 ms. Tests turn it off with game.worker.enabled=false and call the worker directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "game.worker.enabled", havingValue = "true", matchIfMissing = true)
public class WorkerScheduler {

    private final GameWorker worker;

    public WorkerScheduler(GameWorker worker) {
        this.worker = worker;
    }

    @Scheduled(fixedDelayString = "${game.worker.delay-ms:250}")
    public void tick() {
        worker.runOnce();
    }
}
