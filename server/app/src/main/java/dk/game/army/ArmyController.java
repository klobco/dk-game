package dk.game.army;

import dk.game.account.AccountPrincipal;
import dk.game.common.GameException;
import dk.game.rules.BuildingType;
import dk.game.village.VillageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages/{villageId}")
public class ArmyController {

    private final ArmyService armyService;

    public ArmyController(ArmyService armyService) {
        this.armyService = armyService;
    }

    /**
     * {@code kind} is {@code attack} or {@code support}; {@code units} maps unit keys to counts;
     * {@code siegeTarget} is the building trebuchets aim at (optional, the Keep by default).
     */
    public record SendRequest(@NotBlank String kind, int x, int y, Map<String, Long> units, String siegeTarget) {
    }

    @PostMapping("/commands")
    public VillageView send(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                            @Valid @RequestBody SendRequest body) {
        return armyService.send(principal.accountId(), villageId, parseKind(body.kind()), body.x(), body.y(),
                body.units(), parseSiegeTarget(body.siegeTarget()));
    }

    @DeleteMapping("/stations/{stationId}")
    public VillageView sendHome(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                                @PathVariable long stationId) {
        return armyService.sendHome(principal.accountId(), villageId, stationId);
    }

    private static BuildingType parseSiegeTarget(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return BuildingType.fromKey(key);
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("unknown_building");
        }
    }

    private static Movement.Kind parseKind(String kind) {
        return switch (kind.toLowerCase(Locale.ROOT)) {
            case "attack" -> Movement.Kind.ATTACK;
            case "support" -> Movement.Kind.SUPPORT;
            default -> throw GameException.badRequest("invalid_input");
        };
    }
}
