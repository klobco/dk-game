package dk.game.admin;

import dk.game.account.AccountPrincipal;
import dk.game.world.WorldSettings;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The admin portal's API. Only ADMIN accounts get here ({@code AccountStatusFilter} checks every request). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminWorldService worlds;
    private final AdminAccountService accounts;
    private final AdminLog log;

    public AdminController(AdminWorldService worlds, AdminAccountService accounts, AdminLog log) {
        this.worlds = worlds;
        this.accounts = accounts;
        this.log = log;
    }

    public record BanRequest(String reason, Integer days) {
    }

    public record RoleRequest(String role) {
    }

    public record PasswordRequest(String password) {
    }

    public record NameRequest(String name) {
    }

    @GetMapping("/overview")
    public AdminAccountService.Overview overview() {
        return accounts.overview();
    }

    @GetMapping("/worlds")
    public List<AdminWorldService.AdminWorld> worlds() {
        return worlds.list();
    }

    @GetMapping("/balance-versions")
    public List<String> balanceVersions() {
        return worlds.balanceVersions();
    }

    @GetMapping("/worlds/{worldId}")
    public AdminWorldService.AdminWorld world(@PathVariable long worldId) {
        return worlds.get(worldId);
    }

    @PostMapping("/worlds")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminWorldService.AdminWorld createWorld(@AuthenticationPrincipal AccountPrincipal admin,
                                                    @RequestBody WorldSettings body) {
        return worlds.create(admin.accountId(), body);
    }

    @PutMapping("/worlds/{worldId}")
    public AdminWorldService.AdminWorld updateWorld(@AuthenticationPrincipal AccountPrincipal admin,
                                                    @PathVariable long worldId, @RequestBody WorldSettings body) {
        return worlds.update(admin.accountId(), worldId, body);
    }

    @PostMapping("/worlds/{worldId}/npc-villages")
    public dk.game.world.NpcVillageGenerator.Filled fillNpcVillages(@AuthenticationPrincipal AccountPrincipal admin,
                                                                   @PathVariable long worldId) {
        return worlds.fillNpcVillages(admin.accountId(), worldId);
    }

    @GetMapping("/worlds/{worldId}/players")
    public List<AdminAccountService.PlayerRow> players(@PathVariable long worldId,
                                                       @RequestParam(required = false) String q) {
        return accounts.players(worldId, q);
    }

    @PutMapping("/players/{playerId}/name")
    public AdminAccountService.PlayerRow renamePlayer(@AuthenticationPrincipal AccountPrincipal admin,
                                                      @PathVariable long playerId, @RequestBody NameRequest body) {
        return accounts.renamePlayer(admin.accountId(), playerId, body.name());
    }

    @GetMapping("/accounts")
    public List<AdminAccountService.AccountRow> accounts(@RequestParam(required = false) String q,
                                                         @RequestParam(defaultValue = "0") int page) {
        return accounts.search(q, page);
    }

    @GetMapping("/accounts/{accountId}")
    public AdminAccountService.AccountDetail account(@PathVariable long accountId) {
        return accounts.detail(accountId);
    }

    @PostMapping("/accounts/{accountId}/ban")
    public AdminAccountService.AccountRow ban(@AuthenticationPrincipal AccountPrincipal admin,
                                              @PathVariable long accountId, @RequestBody BanRequest body) {
        return accounts.ban(admin.accountId(), accountId, body.reason(), body.days());
    }

    @PostMapping("/accounts/{accountId}/unban")
    public AdminAccountService.AccountRow unban(@AuthenticationPrincipal AccountPrincipal admin,
                                                @PathVariable long accountId) {
        return accounts.unban(admin.accountId(), accountId);
    }

    @PutMapping("/accounts/{accountId}/role")
    public AdminAccountService.AccountRow role(@AuthenticationPrincipal AccountPrincipal admin,
                                               @PathVariable long accountId, @RequestBody RoleRequest body) {
        return accounts.setRole(admin.accountId(), accountId, body.role());
    }

    @PutMapping("/accounts/{accountId}/password")
    public void password(@AuthenticationPrincipal AccountPrincipal admin, @PathVariable long accountId,
                         @RequestBody PasswordRequest body) {
        accounts.setPassword(admin.accountId(), accountId, body.password());
    }

    @GetMapping("/log")
    public List<AdminLog.Entry> log(@RequestParam(required = false) String targetType,
                                    @RequestParam(required = false) Long targetId) {
        return log.recent(200, targetType, targetId);
    }
}
