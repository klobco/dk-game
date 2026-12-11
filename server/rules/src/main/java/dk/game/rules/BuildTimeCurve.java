package dk.game.rules;

/**
 * Shape of building times over levels. A level's time is
 * {@code buildTime.base * scale * buildTime.factor ^ e} with
 * {@code e = max(minExponent, (level - 1) - earlyDiscount / (level - 1))} ({@code minExponent} for level 1),
 * so the first levels go quickly and later ones grow by {@code buildTime.factor} per level.
 *
 * @param scale         multiplier on every building's base time
 * @param earlyDiscount how strongly the first levels are shortened (0 = plain base * factor^(level - 1))
 * @param minExponent   lowest exponent, which sets the time of the very first levels
 */
public record BuildTimeCurve(double scale, double earlyDiscount, double minExponent) {

    public double exponent(int level) {
        if (level <= 1) {
            return earlyDiscount > 0 ? minExponent : 0;
        }
        int n = level - 1;
        return Math.max(minExponent, n - earlyDiscount / n);
    }
}
