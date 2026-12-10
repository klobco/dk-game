package dk.game.village;

import dk.game.account.AccountPrincipal;
import dk.game.common.GameException;
import dk.game.rules.BuildingType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages")
public class VillageController {

    private final VillageService villageService;
    private final BuildService buildService;

    public VillageController(VillageService villageService, BuildService buildService) {
        this.villageService = villageService;
        this.buildService = buildService;
    }

    public record BuildRequest(@NotBlank String building) {
    }

    @GetMapping("/{villageId}")
    public VillageView get(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId) {
        return villageService.viewOwn(principal.accountId(), villageId);
    }

    @PostMapping("/{villageId}/build")
    public VillageView build(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                             @Valid @RequestBody BuildRequest body) {
        return buildService.order(principal.accountId(), villageId, parseBuilding(body.building()));
    }

    @DeleteMapping("/{villageId}/build/{orderId}")
    public VillageView cancel(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                              @PathVariable long orderId) {
        return buildService.cancel(principal.accountId(), villageId, orderId);
    }

    private static BuildingType parseBuilding(String key) {
        try {
            return BuildingType.fromKey(key);
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("unknown_building");
        }
    }
}
