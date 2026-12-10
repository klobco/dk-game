package dk.game.world;

import dk.game.account.AccountPrincipal;
import dk.game.village.Village;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/worlds")
public class WorldController {

    private final WorldService worldService;
    private final dk.game.config.BalanceConfigs balance;

    public WorldController(WorldService worldService, dk.game.config.BalanceConfigs balance) {
        this.worldService = worldService;
        this.balance = balance;
    }

    /** What each bonus village kind gives in this world, by bonus key (fractions: 1.0 = +100%). */
    @GetMapping("/{worldId}/bonuses")
    public java.util.Map<String, dk.game.rules.BonusDef> bonuses(@PathVariable long worldId) {
        return balance.get(worldService.getWorld(worldId).getConfigVersion()).npc().bonuses();
    }

    public record WorldSummary(long id, String name, double speed, int mapSize, boolean openForJoin, Long playerId) {
    }

    /** Letters (including Slovak and Czech diacritics), digits, spaces, underscore and dash. */
    public record JoinRequest(@NotBlank @Pattern(regexp = "^[\\p{L}\\p{N} _-]{3,24}$") String playerName) {
    }

    public record VillageSummary(long id, String name, int x, int y) {
        static VillageSummary of(Village v) {
            return new VillageSummary(v.getId(), v.getName(), v.getX(), v.getY());
        }
    }

    public record PlayerView(long playerId, long worldId, String name, Instant protectedUntil, List<VillageSummary> villages) {
    }

    @GetMapping
    public List<WorldSummary> list(@AuthenticationPrincipal AccountPrincipal principal) {
        Map<Long, Player> joined = worldService.playersOf(principal.accountId()).stream()
                .collect(Collectors.toMap(Player::getWorldId, Function.identity()));
        return worldService.listWorlds().stream()
                .map(w -> new WorldSummary(w.getId(), w.getName(), w.getSpeed(), w.getMapSize(), w.isOpenForJoin(),
                        joined.containsKey(w.getId()) ? joined.get(w.getId()).getId() : null))
                .toList();
    }

    @PostMapping("/{worldId}/join")
    @ResponseStatus(HttpStatus.CREATED)
    public PlayerView join(@AuthenticationPrincipal AccountPrincipal principal,
                           @PathVariable long worldId, @Valid @RequestBody JoinRequest body) {
        WorldService.Joined joined = worldService.join(principal.accountId(), worldId, body.playerName());
        return view(joined.player(), List.of(joined.village()));
    }

    @GetMapping("/{worldId}/me")
    public PlayerView me(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long worldId) {
        Player player = worldService.playerIn(principal.accountId(), worldId);
        List<Village> own = worldService.villagesOf(player);
        if (own.isEmpty()) {
            // Every village was taken: start over with a new village somewhere on the map.
            own = List.of(worldService.restart(player.getId()));
        }
        return view(player, own);
    }

    private static PlayerView view(Player player, List<Village> villages) {
        return new PlayerView(player.getId(), player.getWorldId(), player.getName(), player.getProtectedUntil(),
                villages.stream().map(VillageSummary::of).toList());
    }
}
