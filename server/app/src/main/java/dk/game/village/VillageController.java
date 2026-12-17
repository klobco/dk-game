package dk.game.village;

import dk.game.account.AccountPrincipal;
import dk.game.common.GameException;
import dk.game.rules.BuildingType;
import dk.game.rules.UnitType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages")
public class VillageController {

    private final VillageService villageService;
    private final BuildService buildService;
    private final RecruitService recruitService;
    private final SmithyService smithyService;
    private final VillageNotesService notesService;

    public VillageController(VillageService villageService, BuildService buildService,
                             RecruitService recruitService, SmithyService smithyService,
                             VillageNotesService notesService) {
        this.villageService = villageService;
        this.buildService = buildService;
        this.recruitService = recruitService;
        this.smithyService = smithyService;
        this.notesService = notesService;
    }

    public record NotesRequest(String body) {
    }

    @GetMapping("/{villageId}/notes")
    public VillageNotesService.Notes notes(@AuthenticationPrincipal AccountPrincipal principal,
                                           @PathVariable long villageId) {
        return notesService.get(principal.accountId(), villageId);
    }

    @PutMapping("/{villageId}/notes")
    public VillageNotesService.Notes saveNotes(@AuthenticationPrincipal AccountPrincipal principal,
                                               @PathVariable long villageId, @RequestBody NotesRequest request) {
        return notesService.save(principal.accountId(), villageId, request.body());
    }

    public record RenameRequest(String name) {
    }

    @PutMapping("/{villageId}/name")
    public VillageView rename(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                              @RequestBody RenameRequest request) {
        return villageService.rename(principal.accountId(), villageId, request.name());
    }

    public record BuildRequest(@NotBlank String building) {
    }

    public record RecruitRequest(@NotBlank String unit, int count) {
    }

    public record ResearchRequest(@NotBlank String unit) {
    }

    @GetMapping("/{villageId}/smithy")
    public SmithyService.SmithyView smithy(@AuthenticationPrincipal AccountPrincipal principal,
                                           @PathVariable long villageId) {
        return smithyService.view(principal.accountId(), villageId);
    }

    @PostMapping("/{villageId}/smithy")
    public SmithyService.SmithyView research(@AuthenticationPrincipal AccountPrincipal principal,
                                             @PathVariable long villageId,
                                             @Valid @RequestBody ResearchRequest request) {
        return smithyService.research(principal.accountId(), villageId, parseUnit(request.unit()));
    }

    @DeleteMapping("/{villageId}/smithy/{orderId}")
    public SmithyService.SmithyView cancelResearch(@AuthenticationPrincipal AccountPrincipal principal,
                                                   @PathVariable long villageId, @PathVariable long orderId) {
        return smithyService.cancel(principal.accountId(), villageId, orderId);
    }

    @GetMapping("/{villageId}")
    public VillageView get(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId) {
        return villageService.viewOwn(principal.accountId(), villageId);
    }

    @GetMapping("/{villageId}/buildings/{building}")
    public BuildingDetail building(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                                   @PathVariable String building) {
        return villageService.buildingDetail(principal.accountId(), villageId, parseBuilding(building));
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

    @PostMapping("/{villageId}/recruit")
    public VillageView recruit(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long villageId,
                               @Valid @RequestBody RecruitRequest body) {
        return recruitService.order(principal.accountId(), villageId, parseUnit(body.unit()), body.count());
    }

    @DeleteMapping("/{villageId}/recruit/{orderId}")
    public VillageView cancelRecruit(@AuthenticationPrincipal AccountPrincipal principal,
                                     @PathVariable long villageId, @PathVariable long orderId) {
        return recruitService.cancel(principal.accountId(), villageId, orderId);
    }

    private static UnitType parseUnit(String key) {
        try {
            return UnitType.fromKey(key);
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("unknown_unit");
        }
    }

    private static BuildingType parseBuilding(String key) {
        try {
            return BuildingType.fromKey(key);
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("unknown_building");
        }
    }
}
