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

    @Column(name = "banned_until")
    private Instant bannedUntil;

    @Column(name = "ban_reason")
    private String banReason;

    @Column(nullable = false)
    private String role = ROLE_PLAYER;

    public static final String ROLE_PLAYER = "PLAYER";
    public static final String ROLE_ADMIN = "ADMIN";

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

    public Instant getBannedUntil() {
        return bannedUntil;
    }

    public String getBanReason() {
        return banReason;
    }

    /** Banned now: a ban without an end lasts until lifted. */
    public boolean isBanned(Instant now) {
        return bannedAt != null && (bannedUntil == null || bannedUntil.isAfter(now));
    }

    public void ban(Instant now, Instant until, String reason) {
        this.bannedAt = now;
        this.bannedUntil = until;
        this.banReason = reason;
    }

    public void unban() {
        this.bannedAt = null;
        this.bannedUntil = null;
        this.banReason = null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getRole() {
        return role;
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    public void setRole(String role) {
        this.role = role;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
}
