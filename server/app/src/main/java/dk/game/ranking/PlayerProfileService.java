package dk.game.ranking;

import dk.game.common.GameException;
import dk.game.tribe.TribeService;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import dk.game.world.WorldService;
import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A player's public profile: rank, points and villages. Visible to every player of the same world. */
@Service
public class PlayerProfileService {

    private final WorldService worldService;
    private final PlayerRepository players;
    private final RankingService rankingService;
    private final TribeService tribes;
    private final Clock clock;

    public PlayerProfileService(WorldService worldService, PlayerRepository players, RankingService rankingService,
                                TribeService tribes, Clock clock) {
        this.worldService = worldService;
        this.players = players;
        this.rankingService = rankingService;
        this.tribes = tribes;
        this.clock = clock;
    }

    public record ProfileVillage(long id, String name, int x, int y, long points) {
    }

    /** {@code tribe} is null for players without a tribe. */
    public record Profile(long playerId, String name, long rank, long points, long villageCount, boolean own,
                          boolean protectedPlayer, TribeService.TribeRef tribe, List<ProfileVillage> villages) {
    }

    @Transactional(readOnly = true)
    public Profile profile(long accountId, long worldId, long playerId) {
        Player me = worldService.playerIn(accountId, worldId);
        Player player = players.findById(playerId)
                .filter(p -> p.getWorldId() == worldId)
                .orElseThrow(() -> GameException.notFound("player_not_found"));
        RankingService.Entry entry = rankingService.entryOf(worldId, player);
        List<ProfileVillage> villages = worldService.villagesOf(player).stream()
                .map(v -> new ProfileVillage(v.getId(), v.getName(), v.getX(), v.getY(), v.getPoints()))
                .toList();
        return new Profile(player.getId(), player.getName(), entry.rank(), entry.points(), entry.villages(),
                player.getId().equals(me.getId()), player.isProtectedAt(clock.instant()),
                tribes.tribesOf(List.of(player.getId())).get(player.getId()), villages);
    }
}
