package dk.game.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One login. A person has one account and one player per world. */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String locale;

    @Column(nullable = false)
    private String skin;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "banned_at")
    private Instant bannedAt;

    protected Account() {
    }

    public Account(String email, String passwordHash, String locale, Instant createdAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.locale = locale;
        this.skin = "default";
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public String getSkin() {
        return skin;
    }

    public Instant getBannedAt() {
        return bannedAt;
    }
}
