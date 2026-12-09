package dk.game.rules;

/** Map geometry shared by spawning, travel time and the map view. */
public final class MapRules {

    private MapRules() {
    }

    /** Straight-line distance between two tiles. */
    public static double distance(int x1, int y1, int x2, int y2) {
        return Math.hypot(x2 - x1, y2 - y1);
    }
}
