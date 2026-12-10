package dk.game.event;

import dk.game.village.VillageService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Applies due events. Each event runs in its own transaction, so one broken event never blocks the rest.
 * The work itself lives in the services ({@link VillageService#lockAndSettle}), which also run whenever a
 * player looks at or changes a village, so the worker only makes sure things happen when nobody is looking.
 */
@Component
public class GameWorker {

    private static final Logger log = LoggerFactory.getLogger(GameWorker.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final int BATCH = 100;

    private final GameEventRepository events;
    private final VillageService villageService;
    private final TransactionTemplate tx;
    private final Clock clock;

    public GameWorker(GameEventRepository events, VillageService villageService, TransactionTemplate tx, Clock clock) {
        this.events = events;
        this.villageService = villageService;
        this.tx = tx;
        this.clock = clock;
    }

    /** Processes up to one batch of due events and returns how many it applied. */
    public int runOnce() {
        int applied = 0;
        for (int i = 0; i < BATCH; i++) {
            Instant now = clock.instant();
            Long failedId = null;
            String error = null;
            try {
                Boolean found = tx.execute(status -> {
                    List<GameEvent> due = events.claimDue(now, 1);
                    if (due.isEmpty()) {
                        return false;
                    }
                    GameEvent event = due.getFirst();
                    apply(event, now);
                    event.markDone(now);
                    return true;
                });
                if (!Boolean.TRUE.equals(found)) {
                    break;
                }
                applied++;
            } catch (RuntimeException e) {
                error = e.toString();
                failedId = firstDueId(now);
                log.error("Event failed", e);
            }
            if (failedId != null) {
                recordFailure(failedId, error, now);
            }
        }
        return applied;
    }

    private void apply(GameEvent event, Instant now) {
        switch (event.getType()) {
            case BUILD_FINISHED, MOVEMENT_ARRIVED, NPC_GROWTH -> villageService.lockAndSettle(event.getVillageId(), now);
        }
    }

    private Long firstDueId(Instant now) {
        return tx.execute(status -> events.claimDue(now, 1).stream().findFirst().map(GameEvent::getId).orElse(null));
    }

    private void recordFailure(long eventId, String error, Instant now) {
        tx.executeWithoutResult(status -> events.findById(eventId).ifPresent(e -> {
            Instant retryAt = now.plusSeconds(10L << Math.min(e.getAttempts(), 6));
            e.markFailed(error, MAX_ATTEMPTS, retryAt);
        }));
    }
}
