package dk.game.manor;

import dk.game.common.GameException;
import dk.game.rules.BuildingType;
import dk.game.rules.Resources;
import dk.game.rules.UnitType;
import dk.game.village.Village;
import dk.game.village.VillageService;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Manor: minting gold crowns and showing what the next envoy needs. Crowns belong to the player, not
 * the village. Recruiting envoys is checked in {@code RecruitService} with {@link #checkEnvoys}.
 */
@Service
public class ManorService {

    static final int MAX_MINT = 1_000;

    private final VillageService villageService;
    private final PlayerRepository players;
    private final Crowns crowns;

    public ManorService(VillageService villageService, PlayerRepository players, Crowns crowns) {
        this.villageService = villageService;
        this.players = players;
        this.crowns = crowns;
    }

    /**
     * {@code crownsFree}: crowns not locked by envoys or extra villages; {@code nextEnvoyCrowns}: crowns the
     * next envoy needs; {@code crownCost}: resources for one crown; {@code canMint}: crowns the village can
     * mint now with its resources.
     */
    public record ManorView(int manorLevel, long crownsMinted, long crownsFree, long claims, long nextEnvoyCrowns,
                            Resources crownCost, int canMint) {
    }

    @Transactional
    public ManorView view(long accountId, long villageId) {
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Player player = players.findById(s.village().getPlayerId()).orElseThrow();
        return toView(s, player);
    }

    @Transactional
    public ManorView mint(long accountId, long villageId, int count) {
        if (count < 1 || count > MAX_MINT) {
            throw GameException.badRequest("invalid_count");
        }
        VillageService.Settled s = villageService.lockOwn(accountId, villageId);
        Village village = s.village();
        if (village.level(BuildingType.MANOR) < 1) {
            throw GameException.conflict("manor_required");
        }
        Resources cost = s.config().crownCost(count, s.world().crownCostFactor());
        if (!village.getResources().covers(cost)) {
            throw GameException.conflict("not_enough_resources");
        }
        Player player = players.findByIdForUpdate(village.getPlayerId()).orElseThrow();
        village.setResources(village.getResources().minus(cost), s.now());
        player.mintCrowns(count);
        return toView(s, player);
    }

    /**
     * Checks that the player has the crowns for {@code count} more envoys and locks the player row so two
     * villages can't spend the same crowns. Call with the recruiting village already locked.
     */
    public void checkEnvoys(VillageService.Settled s, UnitType type, int count) {
        if (type != UnitType.ENVOY) {
            return;
        }
        Player player = players.findByIdForUpdate(s.village().getPlayerId()).orElseThrow();
        long claims = crowns.claims(player.getId());
        if (Crowns.free(player.getCrownsMinted(), claims) < Crowns.neededFor(claims, count)) {
            throw GameException.conflict("not_enough_crowns");
        }
    }

    private ManorView toView(VillageService.Settled s, Player player) {
        long claims = crowns.claims(player.getId());
        Resources one = s.config().crownCost(1, s.world().crownCostFactor());
        Resources have = s.village().getResources();
        int canMint = (int) Math.min(MAX_MINT, Math.floor(Math.min(have.timber() / one.timber(),
                Math.min(have.stone() / one.stone(), have.ore() / one.ore()))));
        return new ManorView(s.village().level(BuildingType.MANOR), player.getCrownsMinted(),
                Crowns.free(player.getCrownsMinted(), claims), claims, claims + 1, one.floor(), Math.max(0, canMint));
    }
}
