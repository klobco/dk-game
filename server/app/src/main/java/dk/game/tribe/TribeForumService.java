package dk.game.tribe;

import dk.game.common.GameException;
import dk.game.tribe.TribeRole.Permission;
import dk.game.tribe.TribeService.Membership;
import dk.game.world.Player;
import dk.game.world.WorldService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The tribe's forums. A forum is open to members of its {@code min_role} and up; others get "not found", so they
 * don't learn it exists. Leaders add, rename and remove forums and pin, lock or delete threads; authors edit and
 * delete their own posts.
 */
@Service
public class TribeForumService {

    public static final int THREADS_PAGE = 30;
    public static final int POSTS_PAGE = 30;
    public static final int MAX_FORUMS = 20;
    public static final int MAX_TITLE = 100;
    public static final int MAX_BODY = 20_000;

    private final JdbcTemplate jdbc;
    private final WorldService worlds;
    private final TribeService tribes;
    private final Clock clock;

    public TribeForumService(JdbcTemplate jdbc, WorldService worlds, TribeService tribes, Clock clock) {
        this.jdbc = jdbc;
        this.worlds = worlds;
        this.tribes = tribes;
        this.clock = clock;
    }

    public record ForumView(long id, String name, String defaultKey, String minRole, long threads, long unread,
                            String lastAuthor, Instant lastPostAt) {
    }

    public record LatestThread(long id, long forumId, String title, String lastAuthor, Instant lastPostAt,
                               boolean unread) {
    }

    /** All forums the member can read, the newest threads across them, and whether they may manage forums. */
    public record Forums(List<ForumView> forums, List<LatestThread> latest, boolean canManage) {
    }

    public record ThreadView(long id, String title, String authorName, Instant createdAt, String lastAuthor,
                             Instant lastPostAt, int posts, boolean pinned, boolean locked, boolean unread) {
    }

    public record ForumPage(ForumView forum, List<ThreadView> threads, int page, long total, boolean canManage) {
    }

    public record PostView(long id, Long authorId, String authorName, String body, Instant createdAt,
                           Instant editedAt, boolean canEdit) {
    }

    public record ThreadPage(long forumId, String forumName, String forumKey, ThreadView thread, List<PostView> posts,
                             int page, long total, boolean canReply, boolean canManage) {
    }

    public record Created(long id) {
    }

    // ---- Forums ----

    @Transactional(readOnly = true)
    public Forums forums(long accountId, long worldId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        String roles = TribeService.visibleRoles(m.role());
        List<ForumView> forums = jdbc.query("""
                select f.id, f.name, f.default_key, f.min_role,
                  (select count(*) from tribe_threads th where th.forum_id = f.id),
                  (select count(*) from tribe_threads th
                     left join tribe_thread_reads r on r.thread_id = th.id and r.player_id = tm.player_id
                     where th.forum_id = f.id and th.last_post_at > coalesce(r.read_at, tm.joined_at)),
                  (select th.last_author_name from tribe_threads th where th.forum_id = f.id
                     order by th.last_post_at desc limit 1),
                  (select max(th.last_post_at) from tribe_threads th where th.forum_id = f.id)
                from tribe_forums f join tribe_members tm on tm.player_id = ?
                where f.tribe_id = ? and f.min_role in (%s) order by f.position, f.id
                """.formatted(roles), (rs, i) -> new ForumView(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getLong(5), rs.getLong(6), rs.getString(7), instant(rs.getTimestamp(8))),
                me.getId(), m.tribeId());
        List<LatestThread> latest = jdbc.query("""
                select th.id, th.forum_id, th.title, th.last_author_name, th.last_post_at,
                  th.last_post_at > coalesce(r.read_at, tm.joined_at)
                from tribe_threads th join tribe_forums f on f.id = th.forum_id
                join tribe_members tm on tm.player_id = ?
                left join tribe_thread_reads r on r.thread_id = th.id and r.player_id = tm.player_id
                where f.tribe_id = ? and f.min_role in (%s) order by th.last_post_at desc limit 5
                """.formatted(roles), (rs, i) -> new LatestThread(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getString(4), rs.getTimestamp(5).toInstant(), rs.getBoolean(6)), me.getId(), m.tribeId());
        return new Forums(forums, latest, m.role().can(Permission.MANAGE));
    }

    @Transactional
    public Forums createForum(long accountId, long worldId, String name, String minRole) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = manager(me);
        String n = forumName(name);
        TribeRole role = role(minRole);
        long count = count("select count(*) from tribe_forums where tribe_id = ?", m.tribeId());
        if (count >= MAX_FORUMS) {
            throw GameException.conflict("too_many_forums");
        }
        jdbc.update("insert into tribe_forums (tribe_id, name, min_role, position) values (?, ?, ?, "
                + "(select coalesce(max(position), 0) + 1 from tribe_forums where tribe_id = ?))", m.tribeId(), n,
                role.name(), m.tribeId());
        return forums(accountId, worldId);
    }

    @Transactional
    public Forums updateForum(long accountId, long worldId, long forumId, String name, String minRole) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = manager(me);
        forumOf(m, forumId);
        jdbc.update("update tribe_forums set name = ?, min_role = ? where id = ?", forumName(name),
                role(minRole).name(), forumId);
        return forums(accountId, worldId);
    }

    @Transactional
    public Forums deleteForum(long accountId, long worldId, long forumId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = manager(me);
        forumOf(m, forumId);
        jdbc.update("delete from tribe_forums where id = ?", forumId);
        return forums(accountId, worldId);
    }

    // ---- Threads ----

    @Transactional(readOnly = true)
    public ForumPage forum(long accountId, long worldId, long forumId, int page) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        ForumView forum = visibleForum(me, m, forumId);
        long total = count("select count(*) from tribe_threads where forum_id = ?", forumId);
        List<ThreadView> threads = jdbc.query("""
                select th.id, th.title, th.author_name, th.created_at, th.last_author_name, th.last_post_at,
                  th.post_count, th.pinned, th.locked, th.last_post_at > coalesce(r.read_at, tm.joined_at)
                from tribe_threads th join tribe_members tm on tm.player_id = ?
                left join tribe_thread_reads r on r.thread_id = th.id and r.player_id = tm.player_id
                where th.forum_id = ? order by th.pinned desc, th.last_post_at desc, th.id desc limit ? offset ?
                """, (rs, i) -> thread(rs), me.getId(), forumId, THREADS_PAGE, Math.max(0, page) * THREADS_PAGE);
        return new ForumPage(forum, threads, page, total, m.role().can(Permission.MANAGE));
    }

    @Transactional
    public Created createThread(long accountId, long worldId, long forumId, String title, String body) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        visibleForum(me, m, forumId);
        String t = title(title);
        String b = body(body);
        Instant now = clock.instant();
        Long id = jdbc.queryForObject("""
                insert into tribe_threads (forum_id, title, author_player_id, author_name, created_at, last_post_at,
                  last_author_name) values (?, ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, forumId, t, me.getId(), me.getName(), ts(now), ts(now), me.getName());
        jdbc.update("insert into tribe_posts (thread_id, author_player_id, author_name, body, created_at) "
                + "values (?, ?, ?, ?, ?)", id, me.getId(), me.getName(), b, ts(now));
        markRead(id, me.getId(), now);
        return new Created(id);
    }

    /** Posts oldest first, {@link #POSTS_PAGE} a page; the last page when {@code page} is negative. Marks it read. */
    @Transactional
    public ThreadPage thread(long accountId, long worldId, long threadId, int page) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        long forumId = threadForum(me, m, threadId);
        ThreadView thread = jdbc.queryForObject("""
                select th.id, th.title, th.author_name, th.created_at, th.last_author_name, th.last_post_at,
                  th.post_count, th.pinned, th.locked, false from tribe_threads th where th.id = ?
                """, (rs, i) -> thread(rs), threadId);
        long total = count("select count(*) from tribe_posts where thread_id = ?", threadId);
        int pages = (int) Math.max(1, (total + POSTS_PAGE - 1) / POSTS_PAGE);
        int p = page < 0 || page >= pages ? pages - 1 : page;
        boolean manage = m.role().can(Permission.MANAGE);
        List<PostView> posts = jdbc.query("""
                select id, author_player_id, author_name, body, created_at, edited_at from tribe_posts
                where thread_id = ? order by created_at, id limit ? offset ?
                """, (rs, i) -> {
            Long author = rs.getObject(2, Long.class);
            return new PostView(rs.getLong(1), author, rs.getString(3), rs.getString(4),
                    rs.getTimestamp(5).toInstant(), instant(rs.getTimestamp(6)),
                    manage || me.getId().equals(author));
        }, threadId, POSTS_PAGE, p * POSTS_PAGE);
        markRead(threadId, me.getId(), clock.instant());
        String[] forum = jdbc.queryForObject("select name, default_key from tribe_forums where id = ?",
                (rs, i) -> new String[] {rs.getString(1), rs.getString(2)}, forumId);
        return new ThreadPage(forumId, forum[0], forum[1], thread, posts, p, total, manage || !thread.locked(),
                manage);
    }

    @Transactional
    public void reply(long accountId, long worldId, long threadId, String body) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        threadForum(me, m, threadId);
        String b = body(body);
        Boolean locked = jdbc.queryForObject("select locked from tribe_threads where id = ? for update", Boolean.class,
                threadId);
        if (Boolean.TRUE.equals(locked) && !m.role().can(Permission.MANAGE)) {
            throw GameException.conflict("thread_locked");
        }
        Instant now = clock.instant();
        jdbc.update("insert into tribe_posts (thread_id, author_player_id, author_name, body, created_at) "
                + "values (?, ?, ?, ?, ?)", threadId, me.getId(), me.getName(), b, ts(now));
        jdbc.update("update tribe_threads set last_post_at = ?, last_author_name = ?, post_count = post_count + 1 "
                + "where id = ?", ts(now), me.getName(), threadId);
        markRead(threadId, me.getId(), now);
    }

    @Transactional
    public void updateThread(long accountId, long worldId, long threadId, String title, Boolean pinned,
                             Boolean locked) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = manager(me);
        threadForum(me, m, threadId);
        if (title != null) {
            jdbc.update("update tribe_threads set title = ? where id = ?", title(title), threadId);
        }
        if (pinned != null) {
            jdbc.update("update tribe_threads set pinned = ? where id = ?", pinned, threadId);
        }
        if (locked != null) {
            jdbc.update("update tribe_threads set locked = ? where id = ?", locked, threadId);
        }
    }

    /** Leaders delete any thread; an author deletes their own thread while nobody else has answered. */
    @Transactional
    public void deleteThread(long accountId, long worldId, long threadId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        threadForum(me, m, threadId);
        if (!m.role().can(Permission.MANAGE)) {
            long others = count("select count(*) from tribe_posts where thread_id = ? and "
                    + "author_player_id is distinct from ?", threadId, me.getId());
            if (others > 0) {
                throw forbidden();
            }
        }
        jdbc.update("delete from tribe_threads where id = ?", threadId);
    }

    @Transactional
    public void editPost(long accountId, long worldId, long postId, String body) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        long threadId = ownPost(me, m, postId);
        threadForum(me, m, threadId);
        jdbc.update("update tribe_posts set body = ?, edited_at = ? where id = ?", body(body), ts(clock.instant()),
                postId);
    }

    /** Deleting the first post deletes the whole thread (same rules as {@link #deleteThread}). */
    @Transactional
    public void deletePost(long accountId, long worldId, long postId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = member(me);
        long threadId = ownPost(me, m, postId);
        threadForum(me, m, threadId);
        Long first = jdbc.queryForObject("select id from tribe_posts where thread_id = ? order by created_at, id "
                + "limit 1", Long.class, threadId);
        if (first != null && first == postId) {
            deleteThread(accountId, worldId, threadId);
            return;
        }
        jdbc.update("delete from tribe_posts where id = ?", postId);
        jdbc.update("""
                update tribe_threads th set post_count = post_count - 1,
                  last_post_at = (select max(created_at) from tribe_posts p where p.thread_id = th.id),
                  last_author_name = (select author_name from tribe_posts p where p.thread_id = th.id
                                      order by created_at desc, id desc limit 1)
                where th.id = ?
                """, threadId);
    }

    // ---- Helpers ----

    private ThreadView thread(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ThreadView(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant(),
                rs.getString(5), rs.getTimestamp(6).toInstant(), rs.getInt(7), rs.getBoolean(8), rs.getBoolean(9),
                rs.getBoolean(10));
    }

    private void markRead(long threadId, long playerId, Instant at) {
        jdbc.update("""
                insert into tribe_thread_reads (thread_id, player_id, read_at) values (?, ?, ?)
                on conflict (thread_id, player_id) do update set read_at = greatest(tribe_thread_reads.read_at,
                  excluded.read_at)
                """, threadId, playerId, ts(at));
    }

    private Membership member(Player me) {
        return tribes.membership(me.getId()).orElseThrow(() -> GameException.notFound("not_in_tribe"));
    }

    private Membership manager(Player me) {
        Membership m = member(me);
        if (!m.role().can(Permission.MANAGE)) {
            throw forbidden();
        }
        return m;
    }

    /** The forum if it belongs to the member's tribe (any role); for managing. */
    private void forumOf(Membership m, long forumId) {
        if (count("select count(*) from tribe_forums where id = ? and tribe_id = ?", forumId, m.tribeId()) == 0) {
            throw GameException.notFound("forum_not_found");
        }
    }

    private ForumView visibleForum(Player me, Membership m, long forumId) {
        return forums(me, m).stream().filter(f -> f.id() == forumId).findFirst()
                .orElseThrow(() -> GameException.notFound("forum_not_found"));
    }

    private List<ForumView> forums(Player me, Membership m) {
        return jdbc.query("select id, name, default_key, min_role from tribe_forums where tribe_id = ? "
                        + "and min_role in (" + TribeService.visibleRoles(m.role()) + ")",
                (rs, i) -> new ForumView(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), 0, 0,
                        null, null), m.tribeId());
    }

    /** The thread's forum id, if the member may read it; otherwise "not found". */
    private long threadForum(Player me, Membership m, long threadId) {
        Long forumId = jdbc.query("""
                select th.forum_id from tribe_threads th join tribe_forums f on f.id = th.forum_id
                where th.id = ? and f.tribe_id = ? and f.min_role in (%s)
                """.formatted(TribeService.visibleRoles(m.role())), rs -> rs.next() ? rs.getLong(1) : null,
                threadId, m.tribeId());
        if (forumId == null) {
            throw GameException.notFound("thread_not_found");
        }
        return forumId;
    }

    /** The post's thread, if the player wrote it or may manage the tribe. */
    private long ownPost(Player me, Membership m, long postId) {
        Object[] row = jdbc.query("select thread_id, author_player_id from tribe_posts where id = ?",
                rs -> rs.next() ? new Object[] {rs.getLong(1), rs.getObject(2, Long.class)} : null, postId);
        if (row == null) {
            throw GameException.notFound("post_not_found");
        }
        if (!m.role().can(Permission.MANAGE) && !me.getId().equals(row[1])) {
            throw forbidden();
        }
        return (Long) row[0];
    }

    private static TribeRole role(String value) {
        TribeRole role = TribeRole.parse(value);
        if (role == null) {
            throw GameException.badRequest("tribe_role_invalid");
        }
        return role;
    }

    private static String forumName(String value) {
        String n = value == null ? "" : value.strip();
        if (n.isEmpty() || n.length() > 40) {
            throw GameException.badRequest("forum_name_invalid");
        }
        return n;
    }

    private static String title(String value) {
        String t = value == null ? "" : value.strip();
        if (t.isEmpty()) {
            throw GameException.badRequest("subject_required");
        }
        if (t.length() > MAX_TITLE) {
            throw GameException.badRequest("subject_too_long");
        }
        return t;
    }

    private static String body(String value) {
        String b = value == null ? "" : value.strip();
        if (b.isEmpty()) {
            throw GameException.badRequest("message_empty");
        }
        if (b.length() > MAX_BODY) {
            throw GameException.badRequest("message_too_long");
        }
        return b;
    }

    private static GameException forbidden() {
        return new GameException(HttpStatus.FORBIDDEN, "tribe_forbidden");
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static Timestamp ts(Instant at) {
        return Timestamp.from(at);
    }
}
