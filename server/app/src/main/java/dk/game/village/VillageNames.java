package dk.game.village;

import dk.game.common.GameException;

/**
 * Village names chosen by players. Names are not unique (a thousand villages may be called "001"); the
 * coordinates tell villages apart, so the client always shows a name together with its (x|y).
 */
public final class VillageNames {

    /** Same as the {@code villages.name} column. */
    public static final int MAX_LENGTH = 32;

    private VillageNames() {
    }

    /**
     * Trims the name and squeezes runs of spaces into one. Rejects empty names, names longer than
     * {@link #MAX_LENGTH} characters and invisible or control characters (line breaks, zero-width marks).
     */
    public static String normalize(String raw) {
        String name = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw GameException.badRequest("village_name_empty");
        }
        if (name.codePointCount(0, name.length()) > MAX_LENGTH) {
            throw GameException.badRequest("village_name_too_long");
        }
        if (name.codePoints().anyMatch(c -> c != ' ' && (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT
                || Character.isWhitespace(c) || Character.getType(c) == Character.PRIVATE_USE
                || Character.getType(c) == Character.UNASSIGNED || Character.getType(c) == Character.SURROGATE))) {
            throw GameException.badRequest("village_name_invalid");
        }
        return name;
    }

    /** A name for a village that has none yet (an unowned village taken by a player): the owner's name, cut to fit. */
    public static String fallback(String playerName) {
        String name = playerName == null ? "" : playerName.strip();
        if (name.codePointCount(0, name.length()) > MAX_LENGTH) {
            name = name.substring(0, name.offsetByCodePoints(0, MAX_LENGTH));
        }
        return name;
    }
}
