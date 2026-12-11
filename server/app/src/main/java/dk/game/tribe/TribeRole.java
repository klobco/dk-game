package dk.game.tribe;

import java.util.ArrayList;
import java.util.List;

/**
 * A member's place in their tribe, highest first. Each role can do everything the roles below it can:
 * <ul>
 *   <li>FOUNDER: everything, the only one who can dissolve the tribe or hand the founder role on</li>
 *   <li>LEADER: everything but dissolving: profile, announcement, roles, removing members, forums</li>
 *   <li>DIPLOMAT: diplomacy (allies, non-aggression pacts, enemies) and recruiting</li>
 *   <li>TRUSTED: invites players, accepts applications, reads the hidden forums</li>
 *   <li>MEMBER: reads the important forums</li>
 *   <li>RECRUIT: reads the general forums only</li>
 * </ul>
 */
public enum TribeRole {
    FOUNDER, LEADER, DIPLOMAT, TRUSTED, MEMBER, RECRUIT;

    /** Things a role may do; the client shows them as a table and hides buttons the player can't use. */
    public enum Permission {
        DISSOLVE(FOUNDER), MANAGE(LEADER), DIPLOMACY(DIPLOMAT), INVITE(TRUSTED);

        private final TribeRole minimum;

        Permission(TribeRole minimum) {
            this.minimum = minimum;
        }

        public TribeRole minimum() {
            return minimum;
        }
    }

    /** True if this role is at least {@code other} (FOUNDER is the highest). */
    public boolean atLeast(TribeRole other) {
        return ordinal() <= other.ordinal();
    }

    public boolean above(TribeRole other) {
        return ordinal() < other.ordinal();
    }

    public boolean can(Permission permission) {
        return atLeast(permission.minimum());
    }

    public List<String> permissions() {
        List<String> out = new ArrayList<>();
        for (Permission p : Permission.values()) {
            if (can(p)) {
                out.add(p.name().toLowerCase());
            }
        }
        return out;
    }

    public static TribeRole parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
