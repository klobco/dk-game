package dk.game.rules;

/** A value that grows geometrically per level: value(level) = base * factor^(level - 1). */
public record Growth(double base, double factor) {

    public double at(int level) {
        if (level <= 0) {
            return 0;
        }
        return base * Math.pow(factor, level - 1);
    }
}
