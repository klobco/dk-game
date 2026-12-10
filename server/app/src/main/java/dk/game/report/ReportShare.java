package dk.game.report;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** A public link to a report; the random token is the only key. */
@Entity
@Table(name = "report_shares")
public class ReportShare {

    @Id
    private String token;

    @Column(name = "report_id", nullable = false)
    private long reportId;

    @Column(nullable = false)
    private String hidden;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReportShare() {
    }

    public ReportShare(String token, long reportId, String hidden, Instant createdAt) {
        this.token = token;
        this.reportId = reportId;
        this.hidden = hidden;
        this.createdAt = createdAt;
    }

    public String getToken() {
        return token;
    }

    public long getReportId() {
        return reportId;
    }

    public String getHidden() {
        return hidden;
    }
}
