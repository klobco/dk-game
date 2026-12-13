package dk.game.map;

import dk.game.common.GameException;
import dk.game.tribe.TribeDiplomacyService;
import dk.game.tribe.TribeService;
import dk.game.world.Player;
import dk.game.world.World;
import dk.game.world.WorldService;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The part of a world's map around a tile: who owns which village. Only players of that world can look. */
@Service
public class MapService {

    /** Largest radius one request may ask for (a 31 x 31 area). */
    public static final int MAX_RADIUS = 15;

    /** Largest radius for the minimap (a 121 x 121 area, villages only as coloured dots). */
    public static final int MAX_MINIMAP_RADIUS = 60;

    /** Kinds of dots on the minimap; the last four follow the player's tribe and its diplomacy. */
    public static final int OWN = 1, OTHER = 2, ABANDONED = 3, TRIBE = 4, ALLY = 5, NAP = 6, ENEMY = 7;

    private final WorldService worldService;
    private final EntityManager em;
    private final TribeService tribes;
    private final TribeDiplomacyService diplomacy;
    private final Clock clock;

    public MapService(WorldService worldService, EntityManager em, TribeService tribes,
                      TribeDiplomacyService diplomacy, Clock clock) {
        this.worldService = worldService;
        this.em = em;
        this.tribes = tribes;
        this.diplomacy = diplomacy;
        this.clock = clock;
    }

    /** How the looking player's tribe relates to other players: their tribe and its relation, if any. */
    private final class Relations {
        private final Long myTribe;
        private final Map<Long, TribeDiplomacyService.Kind> kinds;
        private final Map<Long, TribeService.TribeRef> tribeOf;

        Relations(Player me, Set<Long> playerIds) {
            myTribe = tribes.membership(me.getId()).map(TribeService.Membership::tribeId).orElse(null);
            kinds = myTribe == null ? Map.of() : diplomacy.relationsOf(myTribe);
            tribeOf = tribes.tribesOf(new ArrayList<>(playerIds));
        }

        TribeService.TribeRef tribe(Long playerId) {
            return playerId == null ? null : tribeOf.get(playerId);
        }

        /** "tribe", "ally", "nap", "enemy" or null. */
        String relation(Long playerId) {
            TribeService.TribeRef t = tribe(playerId);
            if (t == null || myTribe == null) {
                return null;
            }
            if (t.id() == myTribe) {
                return "tribe";
            }
            TribeDiplomacyService.Kind k = kinds.get(t.id());
            return k == null ? null : k.name().toLowerCase();
        }
    }

    /** Points of all villages and village count of each player. */
    private Map<Long, long[]> playerTotals(Set<Long> playerIds) {
        Map<Long, long[]> out = new HashMap<>();
        if (playerIds.isEmpty()) {
            return out;
        }
        List<Object[]> rows = em.createQuery("""
                        select v.playerId, coalesce(sum(v.points), 0), count(v) from Village v
                        where v.playerId in :ids group by v.playerId""", Object[].class)
                .setParameter("ids", playerIds)
                .getResultList();
        for (Object[] r : rows) {
            out.put((Long) r[0], new long[] {((Number) r[1]).longValue(), ((Number) r[2]).longValue()});
        }
        return out;
    }

    /** Points of all villages of each tribe's members. */
    private Map<Long, Long> tribePoints(Set<Long> tribeIds) {
        Map<Long, Long> out = new HashMap<>();
        if (tribeIds.isEmpty()) {
            return out;
        }
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                        select m.tribe_id, coalesce(sum(v.points), 0) from tribe_members m
                        join villages v on v.player_id = m.player_id
                        where m.tribe_id in (:ids) group by m.tribe_id""")
                .setParameter("ids", tribeIds)
                .getResultList();
        for (Object[] r : rows) {
            out.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        }
        return out;
    }

    private static Set<Long> playerIds(List<Object[]> rows, int column) {
        Set<Long> ids = new HashSet<>();
        for (Object[] r : rows) {
            if (r[column] != null) {
                ids.add((Long) r[column]);
            }
        }
        return ids;
    }

    /**
     * {@code name} is empty for abandoned villages; the client shows a translated label instead. {@code bonus} is
     * the bonus key of a bonus village (owned or not), null otherwise. {@code relation} is how the owner stands
     * to the looking player's tribe: "tribe" (same tribe), "ally", "nap", "enemy" or null. Owner and tribe totals
     * (points of all their villages, village count) are for the hover card; null for abandoned villages.
     */
    public record MapVillage(long id, int x, int y, String name, Long playerId, String playerName,
                             boolean own, boolean abandoned, long points, boolean protectedPlayer,
                             String bonus, Long tribeId, String tribeTag, String relation,
                             Long playerPoints, Long playerVillages, String tribeName, Long tribePoints) {
    }

    public record MapView(long worldId, int mapSize, int x, int y, int radius, List<MapVillage> villages) {
    }

    /** Compact view for the minimap: each village is {@code [x, y, kind]}, kind being OWN, OTHER or ABANDONED. */
    public record MiniMap(long worldId, int mapSize, int x, int y, int radius, List<int[]> villages) {
    }

    @Transactional(readOnly = true)
    public MiniMap minimap(long accountId, long worldId, int x, int y, int radius) {
        if (radius < 1 || radius > MAX_MINIMAP_RADIUS) {
            throw GameException.badRequest("invalid_radius");
        }
        Player me = worldService.playerIn(accountId, worldId);
        int size = worldService.getWorld(worldId).getMapSize();
        int cx = Math.clamp(x, 0, size - 1);
        int cy = Math.clamp(y, 0, size - 1);
        List<Object[]> rows = em.createQuery("""
                        select v.x, v.y, v.playerId from Village v
                        where v.worldId = :world and v.x between :x1 and :x2 and v.y between :y1 and :y2""",
                        Object[].class)
                .setParameter("world", worldId)
                .setParameter("x1", cx - radius).setParameter("x2", cx + radius)
                .setParameter("y1", cy - radius).setParameter("y2", cy + radius)
                .getResultList();
        Relations relations = new Relations(me, playerIds(rows, 2));
        List<int[]> villages = rows.stream().map(r -> {
            Long playerId = (Long) r[2];
            int kind = playerId == null ? ABANDONED : me.getId().equals(playerId) ? OWN
                    : switch (String.valueOf(relations.relation(playerId))) {
                        case "tribe" -> TRIBE;
                        case "ally" -> ALLY;
                        case "nap" -> NAP;
                        case "enemy" -> ENEMY;
                        default -> OTHER;
                    };
            return new int[] {(Integer) r[0], (Integer) r[1], kind};
        }).toList();
        return new MiniMap(worldId, size, cx, cy, radius, villages);
    }

    @Transactional(readOnly = true)
    public MapView area(long accountId, long worldId, int x, int y, int radius) {
        if (radius < 1 || radius > MAX_RADIUS) {
            throw GameException.badRequest("invalid_radius");
        }
        Player me = worldService.playerIn(accountId, worldId);
        Instant now = clock.instant();
        World world = worldService.getWorld(worldId);
        int size = world.getMapSize();
        int cx = Math.clamp(x, 0, size - 1);
        int cy = Math.clamp(y, 0, size - 1);

        List<Object[]> rows = em.createQuery("""
                        select v.id, v.x, v.y, v.name, p.id, p.name, v.points, p.protectedUntil, v.bonus
                        from Village v left join Player p on p.id = v.playerId
                        where v.worldId = :world and v.x between :x1 and :x2 and v.y between :y1 and :y2
                        order by v.y, v.x""", Object[].class)
                .setParameter("world", worldId)
                .setParameter("x1", cx - radius).setParameter("x2", cx + radius)
                .setParameter("y1", cy - radius).setParameter("y2", cy + radius)
                .getResultList();
        Set<Long> owners = playerIds(rows, 4);
        Relations relations = new Relations(me, owners);
        Map<Long, long[]> playerTotals = playerTotals(owners);
        Set<Long> tribeIds = new HashSet<>();
        for (TribeService.TribeRef t : relations.tribeOf.values()) {
            tribeIds.add(t.id());
        }
        Map<Long, Long> tribePoints = tribePoints(tribeIds);
        List<MapVillage> villages = rows.stream().map(r -> {
            Long playerId = (Long) r[4];
            Instant protectedUntil = (Instant) r[7];
            TribeService.TribeRef tribe = relations.tribe(playerId);
            long[] totals = playerId == null ? null : playerTotals.get(playerId);
            return new MapVillage((Long) r[0], (Integer) r[1], (Integer) r[2], (String) r[3], playerId,
                    (String) r[5], me.getId().equals(playerId), playerId == null, (Long) r[6],
                    protectedUntil != null && protectedUntil.isAfter(now), (String) r[8],
                    tribe == null ? null : tribe.id(), tribe == null ? null : tribe.tag(), relations.relation(playerId),
                    totals == null ? null : totals[0], totals == null ? null : totals[1],
                    tribe == null ? null : tribe.name(), tribe == null ? null : tribePoints.get(tribe.id()));
        }).toList();
        return new MapView(worldId, size, cx, cy, radius, villages);
    }
}
