package dk.game.market;

import dk.game.rules.Resource;
import dk.game.rules.Resources;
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
 * An open trade offer: {@code lots} times "sell {@code sellAmount} of one resource for {@code buyAmount} of
 * another". The seller paid the goods for every lot when posting, and the merchants stay reserved.
 */
@Entity
@Table(name = "market_offers")
public class MarketOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "world_id", nullable = false)
    private long worldId;

    @Column(name = "village_id", nullable = false)
    private long villageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sell_resource", nullable = false)
    private Resource sellResource;

    @Column(name = "sell_amount", nullable = false)
    private int sellAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "buy_resource", nullable = false)
    private Resource buyResource;

    @Column(name = "buy_amount", nullable = false)
    private int buyAmount;

    @Column(nullable = false)
    private int lots;

    @Column(name = "merchants_each", nullable = false)
    private int merchantsEach;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MarketOffer() {
    }

    public MarketOffer(long worldId, long villageId, Resource sellResource, int sellAmount, Resource buyResource,
                       int buyAmount, int lots, int merchantsEach, Instant createdAt) {
        this.worldId = worldId;
        this.villageId = villageId;
        this.sellResource = sellResource;
        this.sellAmount = sellAmount;
        this.buyResource = buyResource;
        this.buyAmount = buyAmount;
        this.lots = lots;
        this.merchantsEach = merchantsEach;
        this.createdAt = createdAt;
    }

    /** {@code amount} of one resource and nothing else. */
    public static Resources only(Resource resource, double amount) {
        return switch (resource) {
            case TIMBER -> new Resources(amount, 0, 0);
            case STONE -> new Resources(0, amount, 0);
            case ORE -> new Resources(0, 0, amount);
        };
    }

    public Resources sold(int lotCount) {
        return only(sellResource, (double) sellAmount * lotCount);
    }

    public Resources bought(int lotCount) {
        return only(buyResource, (double) buyAmount * lotCount);
    }

    /** Merchants reserved by the lots still open. */
    public int reservedMerchants() {
        return merchantsEach * lots;
    }

    public void take(int lotCount) {
        this.lots -= lotCount;
    }

    public Long getId() {
        return id;
    }

    public long getWorldId() {
        return worldId;
    }

    public long getVillageId() {
        return villageId;
    }

    public Resource getSellResource() {
        return sellResource;
    }

    public int getSellAmount() {
        return sellAmount;
    }

    public Resource getBuyResource() {
        return buyResource;
    }

    public int getBuyAmount() {
        return buyAmount;
    }

    public int getLots() {
        return lots;
    }

    public int getMerchantsEach() {
        return merchantsEach;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
