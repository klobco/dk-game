package dk.game.world;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** An account's presence in one world. */
@Entity
@Table(name = "players")
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private long accountId;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    @Column(nullable = false)
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "protected_until")
    private Instant protectedUntil;

    /** Gold crowns minted in total; envoys lock part of them (see {@code ConquestSettings}). */
    @Column(name = "crowns_minted", nullable = false)
    private long crownsMinted;

    protected Player() {
    }

    public Player(long accountId, long worldId, String name, Instant createdAt, Instant protectedUntil) {
        this.accountId = accountId;
        this.worldId = worldId;
        this.name = name;
        this.createdAt = createdAt;
        this.protectedUntil = protectedUntil;
    }

    public Long getId() {
        return id;
    }

    public long getAccountId() {
        return accountId;
    }

    public long getWorldId() {
        return worldId;
    }

    public String getName() {
        return name;
    }

    public Instant getProtectedUntil() {
        return protectedUntil;
    }

    public boolean isProtectedAt(Instant at) {
        return protectedUntil != null && protectedUntil.isAfter(at);
    }

    /** Ends beginner protection now, for example when the player attacks someone. */
    public void endProtection(Instant at) {
        if (isProtectedAt(at)) {
            protectedUntil = at;
        }
    }

    public long getCrownsMinted() {
        return crownsMinted;
    }

    public void mintCrowns(long count) {
        crownsMinted += count;
    }

    public void rename(String name) {
        this.name = name;
    }
}
