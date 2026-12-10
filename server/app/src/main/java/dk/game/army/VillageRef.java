package dk.game.army;

/**
 * Enough about another village to show it in a list or report. {@code playerName} and {@code playerId} are
 * null when abandoned ({@code playerId} is also missing in reports written before it existed).
 */
public record VillageRef(long id, String name, int x, int y, String playerName, Long playerId) {
}
