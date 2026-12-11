package dk.game.tribe;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/worlds/{worldId}/tribe/diplomacy")
public class TribeDiplomacyController {

    private final TribeDiplomacyService diplomacy;

    public TribeDiplomacyController(TribeDiplomacyService diplomacy) {
        this.diplomacy = diplomacy;
    }

    public record ProposeRequest(String tag, String kind) {
    }

    @GetMapping
    public TribeDiplomacyService.Diplomacy view(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId) {
        return diplomacy.view(p.accountId(), worldId);
    }

    @PostMapping
    public TribeDiplomacyService.Diplomacy propose(@AuthenticationPrincipal AccountPrincipal p,
                                                   @PathVariable long worldId, @RequestBody ProposeRequest body) {
        return diplomacy.propose(p.accountId(), worldId, body.tag(), body.kind());
    }

    @PostMapping("/requests/{fromTribeId}/accept")
    public TribeDiplomacyService.Diplomacy accept(@AuthenticationPrincipal AccountPrincipal p,
                                                  @PathVariable long worldId, @PathVariable long fromTribeId) {
        return diplomacy.accept(p.accountId(), worldId, fromTribeId);
    }

    @DeleteMapping("/requests/{fromTribeId}")
    public TribeDiplomacyService.Diplomacy decline(@AuthenticationPrincipal AccountPrincipal p,
                                                   @PathVariable long worldId, @PathVariable long fromTribeId) {
        return diplomacy.decline(p.accountId(), worldId, fromTribeId);
    }

    @DeleteMapping("/offers/{toTribeId}")
    public TribeDiplomacyService.Diplomacy cancel(@AuthenticationPrincipal AccountPrincipal p,
                                                  @PathVariable long worldId, @PathVariable long toTribeId) {
        return diplomacy.cancel(p.accountId(), worldId, toTribeId);
    }

    @DeleteMapping("/relations/{otherTribeId}")
    public TribeDiplomacyService.Diplomacy end(@AuthenticationPrincipal AccountPrincipal p,
                                               @PathVariable long worldId, @PathVariable long otherTribeId) {
        return diplomacy.end(p.accountId(), worldId, otherTribeId);
    }
}
