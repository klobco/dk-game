package dk.game.rules;

/** How much survivors carry away: as evenly as possible across the three resources, up to their capacity. */
public final class LootRules {

    private LootRules() {
    }

    public static Resources take(Resources available, long capacity) {
        double[] have = {
            Math.max(0, Math.floor(available.timber())),
            Math.max(0, Math.floor(available.stone())),
            Math.max(0, Math.floor(available.ore()))
        };
        double[] taken = new double[3];
        double left = capacity;
        // Share what is left equally among resources that still have something; repeat when one runs out.
        for (int round = 0; round < 3 && left >= 1; round++) {
            int open = 0;
            for (int i = 0; i < 3; i++) {
                if (have[i] - taken[i] > 0) {
                    open++;
                }
            }
            if (open == 0) {
                break;
            }
            double share = Math.floor(left / open);
            if (share == 0) {
                share = 1;
            }
            for (int i = 0; i < 3 && left >= 1; i++) {
                double take = Math.min(Math.min(share, have[i] - taken[i]), left);
                if (take > 0) {
                    taken[i] += take;
                    left -= take;
                }
            }
        }
        return new Resources(taken[0], taken[1], taken[2]);
    }
}
