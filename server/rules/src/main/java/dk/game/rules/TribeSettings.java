package dk.game.rules;

/**
 * Tribes.
 *
 * @param maxMembers most players one tribe may have (invites and applications stop at this number)
 */
public record TribeSettings(int maxMembers) {

    public TribeSettings {
        if (maxMembers < 1) {
            throw new IllegalArgumentException("tribes.maxMembers must be at least 1");
        }
    }
}
