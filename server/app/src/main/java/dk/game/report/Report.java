package dk.game.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A report a player receives, for example after a battle. {@code data} is JSON the client renders. */
@Entity
@Table(name = "reports")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    @Column(name = "player_id", nullable = false)
    private long playerId;

    @Column(nullable = false)
    private String kind;

    @Column(name = "happened_at", nullable = false)
    private Instant happenedAt;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(nullable = false)
    private String data;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Name of the player who forwarded this copy; null for the player's own reports. */
    @Column(name = "forwarded_by")
    private String forwardedBy;

    /** Parts removed from {@code data} (comma separated), see {@link ReportHiding}. */
    @Column(nullable = false)
    private String hidden = "";

    /** Important reports are kept; the others expire (see {@code ReportCleanup}). */
    @Column(nullable = false)
    private boolean important;

    protected Report() {
    }

    public Report(long worldId, long playerId, String kind, Instant happenedAt, String data) {
        this.worldId = worldId;
        this.playerId = playerId;
        this.kind = kind;
        this.happenedAt = happenedAt;
        this.data = data;
        this.createdAt = happenedAt;
    }

    public Long getId() {
        return id;
    }

    public long getWorldId() {
        return worldId;
    }

    public long getPlayerId() {
        return playerId;
    }

    public String getKind() {
        return kind;
    }

    public Instant getHappenedAt() {
        return happenedAt;
    }

    public boolean isRead() {
        return read;
    }

    public void markRead() {
        this.read = true;
    }

    public String getData() {
        return data;
    }

    public String getForwardedBy() {
        return forwardedBy;
    }

    public String getHidden() {
        return hidden;
    }

    public boolean isImportant() {
        return important;
    }

    public void setImportant(boolean important) {
        this.important = important;
    }

    /** A copy of this report for another player, with some parts removed. */
    public Report forwardTo(long receiverPlayerId, String senderName, String hiddenParts, String hiddenData) {
        Report copy = new Report(worldId, receiverPlayerId, kind, happenedAt, hiddenData);
        copy.forwardedBy = senderName;
        copy.hidden = hiddenParts;
        return copy;
    }
}
