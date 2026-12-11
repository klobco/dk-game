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

@RestController
@RequestMapping("/api/worlds/{worldId}/tribe")
public class TribeForumController {

    private final TribeForumService forums;

    public TribeForumController(TribeForumService forums) {
        this.forums = forums;
    }

    public record ForumRequest(String name, String minRole) {
    }

    public record ThreadRequest(String title, String body) {
    }

    public record ThreadUpdate(String title, Boolean pinned, Boolean locked) {
    }

    public record BodyRequest(String body) {
    }

    @GetMapping("/forums")
    public TribeForumService.Forums list(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId) {
        return forums.forums(p.accountId(), worldId);
    }

    @PostMapping("/forums")
    public TribeForumService.Forums create(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                           @RequestBody ForumRequest body) {
        return forums.createForum(p.accountId(), worldId, body.name(), body.minRole());
    }

    @PutMapping("/forums/{forumId}")
    public TribeForumService.Forums update(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                           @PathVariable long forumId, @RequestBody ForumRequest body) {
        return forums.updateForum(p.accountId(), worldId, forumId, body.name(), body.minRole());
    }

    @DeleteMapping("/forums/{forumId}")
    public TribeForumService.Forums delete(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                           @PathVariable long forumId) {
        return forums.deleteForum(p.accountId(), worldId, forumId);
    }

    @GetMapping("/forums/{forumId}")
    public TribeForumService.ForumPage forum(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                             @PathVariable long forumId, @RequestParam(defaultValue = "0") int page) {
        return forums.forum(p.accountId(), worldId, forumId, page);
    }

    @PostMapping("/forums/{forumId}/threads")
    @ResponseStatus(HttpStatus.CREATED)
    public TribeForumService.Created createThread(@AuthenticationPrincipal AccountPrincipal p,
                                                  @PathVariable long worldId, @PathVariable long forumId,
                                                  @RequestBody ThreadRequest body) {
        return forums.createThread(p.accountId(), worldId, forumId, body.title(), body.body());
    }

    @GetMapping("/threads/{threadId}")
    public TribeForumService.ThreadPage thread(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                                               @PathVariable long threadId,
                                               @RequestParam(defaultValue = "0") int page) {
        return forums.thread(p.accountId(), worldId, threadId, page);
    }

    @PostMapping("/threads/{threadId}/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public void reply(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                      @PathVariable long threadId, @RequestBody BodyRequest body) {
        forums.reply(p.accountId(), worldId, threadId, body.body());
    }

    @PutMapping("/threads/{threadId}")
    public void updateThread(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                             @PathVariable long threadId, @RequestBody ThreadUpdate body) {
        forums.updateThread(p.accountId(), worldId, threadId, body.title(), body.pinned(), body.locked());
    }

    @DeleteMapping("/threads/{threadId}")
    public void deleteThread(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                             @PathVariable long threadId) {
        forums.deleteThread(p.accountId(), worldId, threadId);
    }

    @PutMapping("/posts/{postId}")
    public void editPost(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                         @PathVariable long postId, @RequestBody BodyRequest body) {
        forums.editPost(p.accountId(), worldId, postId, body.body());
    }

    @DeleteMapping("/posts/{postId}")
    public void deletePost(@AuthenticationPrincipal AccountPrincipal p, @PathVariable long worldId,
                           @PathVariable long postId) {
        forums.deletePost(p.accountId(), worldId, postId);
    }
}
