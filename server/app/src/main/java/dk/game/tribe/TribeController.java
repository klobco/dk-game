package dk.game.tribe;

import dk.game.account.AccountPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** {@code /tribe} is the player's own tribe; {@code /tribes/{id}} is any tribe of the world. */
@RestController
@RequestMapping("/api/worlds/{worldId}")
public class TribeController {

    private final TribeService tribes;

    public TribeController(TribeService tribes) {
        this.tribes = tribes;
    }

    public record FoundRequest(String name, String tag) {
    }

    public record ProfileRequest(String name, String tag, String description) {
    }

    public record TextRequest(String text) {
    }

    public record RecruitmentRequest(boolean applicationsOpen) {
    }

    public record RoleRequest(String role) {
    }

    public record InviteRequest(String name) {
    }

    @GetMapping("/tribe")
    public TribeService.Home home(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId) {
        return tribes.home(p.accountId(), worldId);
    }

    @PostMapping("/tribes")
    @ResponseStatus(HttpStatus.CREATED)
    public TribeService.Home found(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                   @RequestBody FoundRequest body) {
        return tribes.found(p.accountId(), worldId, body.name(), body.tag());
    }

    @GetMapping("/tribe/events")
    public TribeService.EventsPage events(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                          @RequestParam(required = false) Long before) {
        return tribes.events(p.accountId(), worldId, before);
    }

    @PostMapping("/tribe/leave")
    public TribeService.Home leave(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId) {
        return tribes.leave(p.accountId(), worldId);
    }

    @DeleteMapping("/tribe")
    public TribeService.Home dissolve(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId) {
        return tribes.dissolve(p.accountId(), worldId);
    }

    @PutMapping("/tribe/profile")
    public TribeService.Home profile(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                     @RequestBody ProfileRequest body) {
        return tribes.updateProfile(p.accountId(), worldId, body.name(), body.tag(), body.description());
    }

    @PutMapping("/tribe/announcement")
    public TribeService.Home announcement(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                          @RequestBody TextRequest body) {
        return tribes.updateAnnouncement(p.accountId(), worldId, body.text());
    }

    @PutMapping("/tribe/recruitment")
    public TribeService.Home recruitment(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                         @RequestBody RecruitmentRequest body) {
        return tribes.updateRecruitment(p.accountId(), worldId, body.applicationsOpen());
    }

    @PutMapping("/tribe/members/{playerId}/role")
    public TribeService.Home role(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                  @PathVariable long playerId, @RequestBody RoleRequest body) {
        return tribes.setRole(p.accountId(), worldId, playerId, body.role());
    }

    @DeleteMapping("/tribe/members/{playerId}")
    public TribeService.Home kick(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                  @PathVariable long playerId) {
        return tribes.kick(p.accountId(), worldId, playerId);
    }

    @PostMapping("/tribe/invites")
    public TribeService.Home invite(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                    @RequestBody InviteRequest body) {
        return tribes.invite(p.accountId(), worldId, body.name());
    }

    @DeleteMapping("/tribe/invites/{playerId}")
    public TribeService.Home cancelInvite(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                          @PathVariable long playerId) {
        return tribes.cancelInvite(p.accountId(), worldId, playerId);
    }

    @PostMapping("/tribe/applications/{playerId}/accept")
    public TribeService.Home acceptApplication(@AuthenticationPrincipal AccountPrincipal p,
                                               @PathVariable long worldId, @PathVariable long playerId) {
        return tribes.acceptApplication(p.accountId(), worldId, playerId);
    }

    @DeleteMapping("/tribe/applications/{playerId}")
    public TribeService.Home rejectApplication(@AuthenticationPrincipal AccountPrincipal p,
                                               @PathVariable long worldId, @PathVariable long playerId) {
        return tribes.rejectApplication(p.accountId(), worldId, playerId);
    }

    @PostMapping("/tribe-invites/{tribeId}/accept")
    public TribeService.Home acceptInvite(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                          @PathVariable long tribeId) {
        return tribes.acceptInvite(p.accountId(), worldId, tribeId);
    }

    @DeleteMapping("/tribe-invites/{tribeId}")
    public TribeService.Home declineInvite(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                           @PathVariable long tribeId) {
        return tribes.declineInvite(p.accountId(), worldId, tribeId);
    }

    @GetMapping("/tribes/{tribeId}")
    public TribeService.Profile tribe(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                      @PathVariable long tribeId) {
        return tribes.profile(p.accountId(), worldId, tribeId);
    }

    @PostMapping("/tribes/{tribeId}/application")
    public TribeService.Profile apply(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                      @PathVariable long tribeId, @RequestBody TextRequest body) {
        return tribes.apply(p.accountId(), worldId, tribeId, body.text());
    }

    @DeleteMapping("/tribes/{tribeId}/application")
    public TribeService.Profile withdraw(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                         @PathVariable long tribeId) {
        return tribes.withdraw(p.accountId(), worldId, tribeId);
    }

    @GetMapping("/tribe-ranking")
    public TribeService.Ranking ranking(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                        @RequestParam(defaultValue = "0") int page) {
        return tribes.ranking(p.accountId(), worldId, page);
    }
}
