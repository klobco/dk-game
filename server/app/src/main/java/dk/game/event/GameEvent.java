package dk.game.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A moment when something in a village must happen even if nobody is looking: a building finishes,
 * later a unit batch or an army arrives. The worker wakes the village at {@code dueAt}.
 */
@Entity
@Table(name = "events")
public class GameEvent {

    public enum Type {
        BUILD_FINISHED,
        MOVEMENT_ARRIVED,
        NPC_GROWTH
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(name = "village_id", nullable = false)
    private long villageId;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "done_at")
    private Instant doneAt;

    protected GameEvent() {
    }

    public GameEvent(long worldId, Type type, long villageId, Instant dueAt, Instant createdAt) {
        this.worldId = worldId;
        this.type = type;
        this.villageId = villageId;
        this.dueAt = dueAt;
        this.status = "pending";
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Type getType() {
        return type;
    }

    public long getVillageId() {
        return villageId;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public String getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public void markDone(Instant at) {
        this.status = "done";
        this.doneAt = at;
    }

    /** Records a failure and retries later; after {@code maxAttempts} the event stops and waits for a person. */
    public void markFailed(String error, int maxAttempts, Instant retryAt) {
        this.attempts++;
        this.dueAt = retryAt;
        this.lastError = error == null ? "unknown" : error.substring(0, Math.min(error.length(), 2000));
        if (attempts >= maxAttempts) {
            this.status = "failed";
        }
    }
}
