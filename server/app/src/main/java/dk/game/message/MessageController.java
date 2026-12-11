package dk.game.message;

import dk.game.account.AccountPrincipal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MessageController {

    private final MessageService messages;

    public MessageController(MessageService messages) {
        this.messages = messages;
    }

    public record StartRequest(List<String> to, String subject, String body) {
    }

    public record Started(long id) {
    }

    public record ReplyRequest(String body) {
    }

    public record ResolveRequest(List<String> coords, List<String> players, List<String> tribes) {
    }

    @GetMapping("/api/worlds/{worldId}/conversations")
    public List<MessageService.ConversationSummary> list(@AuthenticationPrincipal AccountPrincipal principal,
                                                         @PathVariable long worldId) {
        return messages.list(principal.accountId(), worldId);
    }

    @PostMapping("/api/worlds/{worldId}/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public Started start(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long worldId,
                         @RequestBody StartRequest body) {
        return new Started(messages.start(principal.accountId(), worldId, body.to(), body.subject(), body.body()));
    }

    @GetMapping("/api/conversations/{id}")
    public MessageService.ConversationView open(@AuthenticationPrincipal AccountPrincipal principal,
                                                @PathVariable long id, @RequestParam(required = false) Long before) {
        return messages.open(principal.accountId(), id, before);
    }

    @PostMapping("/api/conversations/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public void reply(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id,
                      @RequestBody ReplyRequest body) {
        messages.reply(principal.accountId(), id, body.body());
    }

    @DeleteMapping("/api/conversations/{id}")
    public void leave(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
        messages.leave(principal.accountId(), id);
    }

    @PostMapping("/api/worlds/{worldId}/resolve-tags")
    public MessageService.ResolvedTags resolve(@AuthenticationPrincipal AccountPrincipal principal,
                                               @PathVariable long worldId, @RequestBody ResolveRequest body) {
        return messages.resolve(principal.accountId(), worldId, body.coords(), body.players(), body.tribes());
    }
}
