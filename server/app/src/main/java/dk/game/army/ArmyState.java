package dk.game.army;

import dk.game.rules.UnitType;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A village's troops outside the village itself.
 *
 * @param own      movements of this village's troops (going out or coming home)
 * @param incoming armies of other villages coming here
 * @param hosted   support from other villages standing here
 * @param awayStations this village's troops supporting other villages
 * @param refs     names and positions of every village mentioned above
 * @param awayUnits all of this village's units outside it (they still use its population)
 * @param unreadReports reports the owner has not opened yet
 * @param unreadMessages conversations with messages the owner has not read yet
 * @param tribeNotices   invites, applications and diplomacy requests waiting in the tribe screens
 * @param protectedUntil end of the owner's beginner protection (null for none)
 */
public record ArmyState(List<Movement> own, List<Movement> incoming, List<Station> hosted, List<Station> awayStations,
                        Map<Long, VillageRef> refs, Map<UnitType, Long> awayUnits, long unreadReports,
                        long unreadMessages, long tribeNotices, Instant protectedUntil) {

    public Map<UnitType, Long> away() {
        return awayUnits;
    }
}
