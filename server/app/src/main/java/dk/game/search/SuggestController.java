package dk.game.search;

import dk.game.account.AccountPrincipal;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SuggestController {

    private final SuggestService suggest;

    public SuggestController(SuggestService suggest) {
        this.suggest = suggest;
    }

    @GetMapping("/api/worlds/{worldId}/suggest")
    public List<SuggestService.Suggestion> suggest(@AuthenticationPrincipal AccountPrincipal principal,
                                                   @PathVariable long worldId, @RequestParam String kind,
                                                   @RequestParam(defaultValue = "") String q,
                                                   @RequestParam(required = false) Integer x,
                                                   @RequestParam(required = false) Integer y) {
        return suggest.suggest(principal.accountId(), worldId, kind, q, x, y);
    }
}
