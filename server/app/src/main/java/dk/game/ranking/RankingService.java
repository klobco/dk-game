package dk.game.ranking;

import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.WorldService;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Players of a world ordered by the points of all their villages. */
@Service
public class RankingService {

    public static final int PAGE_SIZE = 50;

    private final WorldService worldService;
    private final EntityManager em;

    public RankingService(WorldService worldService, EntityManager em) {
        this.worldService = worldService;
        this.em = em;
    }

    public record Entry(long rank, long playerId, String name, long points, long villages) {
    }

    public record Ranking(int page, int pageSize, long totalPlayers, Entry me, List<Entry> players) {
    }

    /** One player's rank, points and village count in their world. */
    @Transactional(readOnly = true)
    public Entry entryOf(long worldId, Player player) {
        long points = ((Number) em.createQuery(
                        "select coalesce(sum(v.points), 0) from Village v where v.playerId = :player")
                .setParameter("player", player.getId()).getSingleResult()).longValue();
        long villages = em.createQuery("select count(v) from Village v where v.playerId = :player", Long.class)
                .setParameter("player", player.getId()).getSingleResult();
        // Players ahead: more points, or the same points and joined earlier (lower id), as in the list order.
        Number ahead = (Number) em.createNativeQuery("""
                        select count(*) from (
                            select p.id, coalesce(sum(v.points), 0) as pts
                            from players p left join villages v on v.player_id = p.id
                            where p.world_id = ?1
                            group by p.id
                        ) t where t.pts > ?2 or (t.pts = ?2 and t.id < ?3)""")
                .setParameter(1, worldId).setParameter(2, points).setParameter(3, player.getId())
                .getSingleResult();
        return new Entry(ahead.longValue() + 1, player.getId(), player.getName(), points, villages);
    }

    @Transactional(readOnly = true)
    public Ranking players(long accountId, long worldId, int page) {
        if (page < 0) {
            throw GameException.badRequest("invalid_input");
        }
        Player me = worldService.playerIn(accountId, worldId);
        List<Object[]> rows = em.createQuery("""
                        select p.id, p.name, coalesce(sum(v.points), 0), count(v)
                        from Player p left join Village v on v.playerId = p.id
                        where p.worldId = :world
                        group by p.id, p.name
                        order by coalesce(sum(v.points), 0) desc, p.id asc""", Object[].class)
                .setParameter("world", worldId)
                .setFirstResult(page * PAGE_SIZE)
                .setMaxResults(PAGE_SIZE)
                .getResultList();
        List<Entry> entries = new ArrayList<>();
        long rank = (long) page * PAGE_SIZE;
        for (Object[] r : rows) {
            entries.add(new Entry(++rank, (Long) r[0], (String) r[1], ((Number) r[2]).longValue(), (Long) r[3]));
        }

        long total = em.createQuery("select count(p) from Player p where p.worldId = :world", Long.class)
                .setParameter("world", worldId).getSingleResult();
        Entry mine = entryOf(worldId, me);
        return new Ranking(page, PAGE_SIZE, total, mine, entries);
    }
}
