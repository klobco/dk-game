package dk.game.army;

/** Enough about another village to show it in a list or report. {@code playerName} is null when abandoned. */
public record VillageRef(long id, String name, int x, int y, String playerName) {
}
