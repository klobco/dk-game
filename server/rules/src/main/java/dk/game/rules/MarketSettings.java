package dk.game.rules;

/**
 * Merchants of the Market.
 *
 * @param carryPerMerchant resources one merchant carries
 * @param minutesPerTile   merchant travel time per tile at world pace 1
 * @param merchantsBase    merchants per Market level; a village has {@code round(L x base x growth^(L-1))}
 * @param merchantGrowth   growth of merchants per level
 * @param maxRatio         an offer may ask at most this many times what it gives, and give at most this many
 *                         times what it asks (keeps offers from moving resources between players for free)
 */
public record MarketSettings(int carryPerMerchant, double minutesPerTile, double merchantsBase,
                             double merchantGrowth, double maxRatio) {
}
