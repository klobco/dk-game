package dk.game.rules;

/** An immutable amount of each resource. Amounts may be fractional while production accumulates. */
public record Resources(double timber, double stone, double ore) {

    public static final Resources ZERO = new Resources(0, 0, 0);

    public static Resources of(double timber, double stone, double ore) {
        return new Resources(timber, stone, ore);
    }

    public double get(Resource resource) {
        return switch (resource) {
            case TIMBER -> timber;
            case STONE -> stone;
            case ORE -> ore;
        };
    }

    public Resources plus(Resources other) {
        return new Resources(timber + other.timber, stone + other.stone, ore + other.ore);
    }

    public Resources minus(Resources other) {
        return new Resources(timber - other.timber, stone - other.stone, ore - other.ore);
    }

    public Resources times(double factor) {
        return new Resources(timber * factor, stone * factor, ore * factor);
    }

    /** True when every amount here is at least the matching amount in {@code cost}. */
    public boolean covers(Resources cost) {
        return timber >= cost.timber && stone >= cost.stone && ore >= cost.ore;
    }

    /** Rounds every amount down to whole units, as shown to players. */
    public Resources floor() {
        return new Resources(Math.floor(timber), Math.floor(stone), Math.floor(ore));
    }

    /** Rounds every amount to the nearest whole unit (costs in the balance data). */
    public Resources round() {
        return new Resources(Math.round(timber), Math.round(stone), Math.round(ore));
    }
}
