package dk.game.rules;

/**
 * Envoys, gold crowns and taking over villages.
 *
 * <p>A player's envoys "claim" crowns: the Nth envoy needs N crowns, so a player with N envoys (alive, in
 * training or away) and V villages has {@code claims = N + V - 1} and has locked
 * {@code 1 + 2 + ... + claims} of the crowns minted. A dead envoy frees its crowns again.
 *
 * @param crownCost               resources for minting one gold crown in the Manor (times the world's
 *                                crown cost multiplier)
 * @param allegianceDropMin       least allegiance one surviving envoy takes from a village
 * @param allegianceDropMax       most allegiance one surviving envoy takes
 * @param allegianceRegenPerHour  allegiance a village wins back per hour (times the world's multiplier)
 * @param allegianceAfterConquest allegiance of a village right after it changed hands
 * @param maxDistance             envoys can't be sent further than this many tiles
 */
public record ConquestSettings(Resources crownCost, double allegianceDropMin, double allegianceDropMax,
                               double allegianceRegenPerHour, double allegianceAfterConquest,
                               double maxDistance) {

    /** Crowns locked by {@code claims} envoys and conquered villages: 1 + 2 + ... + claims. */
    public static long crownsLocked(long claims) {
        return claims <= 0 ? 0 : claims * (claims + 1) / 2;
    }
}
