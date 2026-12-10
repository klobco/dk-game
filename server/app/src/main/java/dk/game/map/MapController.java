package dk.game.map;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping("/api/worlds/{worldId}/map")
    public MapService.MapView area(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long worldId,
                                   @RequestParam int x, @RequestParam int y,
                                   @RequestParam(defaultValue = "7") int radius) {
        return mapService.area(principal.accountId(), worldId, x, y, radius);
    }

    @GetMapping("/api/worlds/{worldId}/minimap")
    public MapService.MiniMap minimap(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long worldId,
                                      @RequestParam int x, @RequestParam int y,
                                      @RequestParam(defaultValue = "50") int radius) {
        return mapService.minimap(principal.accountId(), worldId, x, y, radius);
    }
}
