package dk.game.map;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.World;
import dk.game.world.WorldService;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The part of a world's map around a tile: who owns which village. Only players of that world can look. */
@Service
public class MapService {

    /** Largest radius one request may ask for (a 31 x 31 area). */
    public static final int MAX_RADIUS = 15;

    /** Largest radius for the minimap (a 121 x 121 area, villages only as coloured dots). */
    public static final int MAX_MINIMAP_RADIUS = 60;

    /** Kinds of dots on the minimap. */
    public static final int OWN = 1, OTHER = 2, ABANDONED = 3;

    private final WorldService worldService;
    private final EntityManager em;
    private final Clock clock;

    public MapService(WorldService worldService, EntityManager em, Clock clock) {
        this.worldService = worldService;
        this.em = em;
        this.clock = clock;
    }

    /**
     * {@code name} is empty for abandoned villages; the client shows a translated label instead. {@code bonus} is
     * the bonus key of a bonus village (owned or not), null otherwise.
     */
    public record MapVillage(long id, int x, int y, String name, Long playerId, String playerName,
                             boolean own, boolean abandoned, long points, boolean protectedPlayer,
                             String bonus) {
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
        List<int[]> villages = rows.stream().map(r -> {
            Long playerId = (Long) r[2];
            int kind = playerId == null ? ABANDONED : me.getId().equals(playerId) ? OWN : OTHER;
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
        List<MapVillage> villages = rows.stream().map(r -> {
            Long playerId = (Long) r[4];
            Instant protectedUntil = (Instant) r[7];
            return new MapVillage((Long) r[0], (Integer) r[1], (Integer) r[2], (String) r[3], playerId,
                    (String) r[5], me.getId().equals(playerId), playerId == null, (Long) r[6],
                    protectedUntil != null && protectedUntil.isAfter(now), (String) r[8]);
        }).toList();
        return new MapView(worldId, size, cx, cy, radius, villages);
    }
}
