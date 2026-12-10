package dk.game.manor;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages/{villageId}/manor")
public class ManorController {

    private final ManorService manor;

    public ManorController(ManorService manor) {
        this.manor = manor;
    }

    public record MintRequest(int count) {
    }

    @GetMapping
    public ManorService.ManorView view(@AuthenticationPrincipal AccountPrincipal principal,
                                       @PathVariable long villageId) {
        return manor.view(principal.accountId(), villageId);
    }

    @PostMapping("/mint")
    public ManorService.ManorView mint(@AuthenticationPrincipal AccountPrincipal principal,
                                       @PathVariable long villageId, @RequestBody MintRequest body) {
        return manor.mint(principal.accountId(), villageId, body.count());
    }
}
