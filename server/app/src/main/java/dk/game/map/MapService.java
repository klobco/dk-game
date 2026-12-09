package dk.game.map;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.World;
import dk.game.world.WorldService;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The part of a world's map around a tile: who owns which village. Only players of that world can look. */
@Service
public class MapService {

    /** Largest radius one request may ask for (a 31 x 31 area). */
    public static final int MAX_RADIUS = 15;

    private final WorldService worldService;
    private final EntityManager em;

    public MapService(WorldService worldService, EntityManager em) {
        this.worldService = worldService;
        this.em = em;
    }

    public record MapVillage(long id, int x, int y, String name, Long playerId, String playerName,
                             boolean own, boolean abandoned) {
    }

    public record MapView(long worldId, int mapSize, int x, int y, int radius, List<MapVillage> villages) {
    }

    @Transactional(readOnly = true)
    public MapView area(long accountId, long worldId, int x, int y, int radius) {
        if (radius < 1 || radius > MAX_RADIUS) {
            throw GameException.badRequest("invalid_radius");
        }
        Player me = worldService.playerIn(accountId, worldId);
        World world = worldService.getWorld(worldId);
        int size = world.getMapSize();
        int cx = Math.clamp(x, 0, size - 1);
        int cy = Math.clamp(y, 0, size - 1);

        List<Object[]> rows = em.createQuery("""
                        select v.id, v.x, v.y, v.name, p.id, p.name
                        from Village v left join Player p on p.id = v.playerId
                        where v.worldId = :world and v.x between :x1 and :x2 and v.y between :y1 and :y2
                        order by v.y, v.x""", Object[].class)
                .setParameter("world", worldId)
                .setParameter("x1", cx - radius).setParameter("x2", cx + radius)
                .setParameter("y1", cy - radius).setParameter("y2", cy + radius)
                .getResultList();
        List<MapVillage> villages = rows.stream().map(r -> {
            Long playerId = (Long) r[4];
            return new MapVillage((Long) r[0], (Integer) r[1], (Integer) r[2], (String) r[3], playerId,
                    (String) r[5], me.getId().equals(playerId), playerId == null);
        }).toList();
        return new MapView(worldId, size, cx, cy, radius, villages);
    }
}
