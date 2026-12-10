package dk.game.ranking;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RankingController {

    private final RankingService rankingService;
    private final PlayerProfileService profileService;

    public RankingController(RankingService rankingService, PlayerProfileService profileService) {
        this.rankingService = rankingService;
        this.profileService = profileService;
    }

    @GetMapping("/api/worlds/{worldId}/players/{playerId}")
    public PlayerProfileService.Profile profile(@AuthenticationPrincipal AccountPrincipal principal,
                                                @PathVariable long worldId, @PathVariable long playerId) {
        return profileService.profile(principal.accountId(), worldId, playerId);
    }

    @GetMapping("/api/worlds/{worldId}/ranking")
    public RankingService.Ranking players(@AuthenticationPrincipal AccountPrincipal principal,
                                          @PathVariable long worldId, @RequestParam(defaultValue = "0") int page) {
        return rankingService.players(principal.accountId(), worldId, page);
    }
}
