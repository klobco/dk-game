package dk.game.village;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages")
public class VillageController {

    private final VillageService villageService;

    public VillageController(VillageService villageService) {
        this.villageService = villageService;
    }

    @GetMapping("/{villageId}")
    public VillageView get(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId) {
        return villageService.viewOwn(principal.accountId(), villageId);
    }
}
