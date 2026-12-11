package dk.game.message;

import dk.game.common.GameException;
import dk.game.tribe.TribeService;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Messages between players of one world. A conversation has members; each member has a {@code last_read_at}, so a
 * conversation is unread for a member while someone else wrote after that time. Deleting a conversation only makes
 * the player leave it; the last one to leave removes it.
 */
@Service
public class MessageService {

    public static final int MAX_BODY = 10_000;
    public static final int MAX_SUBJECT = 100;
    public static final int MAX_RECIPIENTS = 20;
    public static final int PAGE_SIZE = 50;
    public static final int MAX_TAGS = 100;

    private static final Pattern COORD = Pattern.compile("^(\\d{1,4})\\|(\\d{1,4})$");

    private final JdbcTemplate jdbc;
    private final PlayerRepository players;
    private final TribeService tribes;
    private final Clock clock;

    public MessageService(JdbcTemplate jdbc, PlayerRepository players, TribeService tribes, Clock clock) {
        this.jdbc = jdbc;
        this.players = players;
        this.tribes = tribes;
        this.clock = clock;
    }

    public record Member(long id, String name) {
    }

    public record ConversationSummary(long id, String subject, List<Member> members, Instant lastMessageAt,
                                      boolean unread, String lastAuthor) {
    }

    public record MessageView(long id, Long authorId, String authorName, String body, Instant createdAt) {
    }

    public record ConversationView(long id, String subject, List<Member> members, List<MessageView> messages,
                                   boolean more) {
    }

    public record VillageTag(long id, String name, int x, int y, Long playerId, String playerName) {
    }

    public record PlayerTag(long id, String name) {
    }

    /**
     * Names for tags in a message: keys are the coordinates ("512|555"), the lower-case player names and the
     * lower-case tribe tags asked for.
     */
    public record ResolvedTags(Map<String, VillageTag> villages, Map<String, PlayerTag> players,
                               Map<String, TribeService.TribeRef> tribes) {
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> list(long accountId, long worldId) {
        Player me = player(accountId, worldId);
        List<ConversationSummary> rows = jdbc.query("""
                select c.id, c.subject, c.last_message_at,
                  exists (select 1 from messages m where m.conversation_id = c.id
                          and m.author_player_id <> cm.player_id and m.created_at > cm.last_read_at) as unread,
                  (select p.name from messages m join players p on p.id = m.author_player_id
                   where m.conversation_id = c.id order by m.created_at desc, m.id desc limit 1) as last_author
                from conversation_members cm join conversations c on c.id = cm.conversation_id
                where cm.player_id = ? order by c.last_message_at desc, c.id desc limit 200
                """, (rs, i) -> new ConversationSummary(rs.getLong("id"), rs.getString("subject"), List.of(),
                rs.getTimestamp("last_message_at").toInstant(), rs.getBoolean("unread"), rs.getString("last_author")),
                me.getId());
        if (rows.isEmpty()) {
            return rows;
        }
        Map<Long, List<Member>> members = members(rows.stream().map(ConversationSummary::id).toList());
        return rows.stream().map(r -> new ConversationSummary(r.id(), r.subject(),
                members.getOrDefault(r.id(), List.of()), r.lastMessageAt(), r.unread(), r.lastAuthor())).toList();
    }

    /** Conversations of the player with a message from someone else they have not read yet. */
    public long unreadCount(long playerId) {
        Long n = jdbc.queryForObject("""
                select count(*) from conversation_members cm where cm.player_id = ? and exists (
                  select 1 from messages m where m.conversation_id = cm.conversation_id
                  and m.author_player_id <> cm.player_id and m.created_at > cm.last_read_at)
                """, Long.class, playerId);
        return n == null ? 0 : n;
    }

    @Transactional
    public long start(long accountId, long worldId, List<String> to, String subject, String body) {
        Player me = player(accountId, worldId);
        String text = body(body);
        String title = subject == null ? "" : subject.strip();
        if (title.isEmpty()) {
            throw GameException.badRequest("subject_required");
        }
        if (title.length() > MAX_SUBJECT) {
            throw GameException.badRequest("subject_too_long");
        }
        Set<String> names = new LinkedHashSet<>();
        if (to != null) {
            to.stream().filter(n -> n != null && !n.isBlank()).map(String::strip).forEach(names::add);
        }
        if (names.isEmpty()) {
            throw GameException.badRequest("recipients_required");
        }
        if (names.size() > MAX_RECIPIENTS) {
            throw GameException.badRequest("too_many_recipients");
        }
        Set<Long> memberIds = new LinkedHashSet<>();
        memberIds.add(me.getId());
        for (String name : names) {
            Player p = players.findByName(worldId, name).orElseThrow(() -> GameException.notFound("player_not_found"));
            memberIds.add(p.getId());
        }
        if (memberIds.size() < 2) {
            throw GameException.badRequest("cannot_message_self");
        }
        Instant now = clock.instant();
        Long id = jdbc.queryForObject("insert into conversations (world_id, subject, created_at, last_message_at) "
                + "values (?, ?, ?, ?) returning id", Long.class, worldId, title, ts(now), ts(now));
        for (long memberId : memberIds) {
            // Recipients have not read anything yet; the author has read their own message.
            jdbc.update("insert into conversation_members (conversation_id, player_id, last_read_at) values (?, ?, ?)",
                    id, memberId, ts(memberId == me.getId() ? now : Instant.EPOCH));
        }
        insertMessage(id, me.getId(), text, now);
        return id;
    }

    @Transactional
    public void reply(long accountId, long conversationId, String body) {
        String text = body(body);
        Player me = member(accountId, conversationId);
        Instant now = clock.instant();
        insertMessage(conversationId, me.getId(), text, now);
        jdbc.update("update conversations set last_message_at = ? where id = ?", ts(now), conversationId);
        jdbc.update("update conversation_members set last_read_at = ? where conversation_id = ? and player_id = ?",
                ts(now), conversationId, me.getId());
    }

    /** Messages newest first, {@link #PAGE_SIZE} at a time before {@code beforeId}; marks the conversation read. */
    @Transactional
    public ConversationView open(long accountId, long conversationId, Long beforeId) {
        Player me = member(accountId, conversationId);
        String subject = jdbc.queryForObject("select subject from conversations where id = ?", String.class,
                conversationId);
        String sql = "select m.id, m.author_player_id, p.name, m.body, m.created_at from messages m "
                + "left join players p on p.id = m.author_player_id where m.conversation_id = ? "
                + (beforeId == null ? "" : "and m.id < " + beforeId.longValue() + " ")
                + "order by m.created_at desc, m.id desc limit ?";
        List<MessageView> messages = jdbc.query(sql, (rs, i) -> new MessageView(rs.getLong(1),
                rs.getObject(2, Long.class), rs.getString(3), rs.getString(4), rs.getTimestamp(5).toInstant()),
                conversationId, PAGE_SIZE + 1);
        boolean more = messages.size() > PAGE_SIZE;
        if (more) {
            messages = messages.subList(0, PAGE_SIZE);
        }
        jdbc.update("update conversation_members set last_read_at = greatest(last_read_at, ?) "
                + "where conversation_id = ? and player_id = ?", ts(clock.instant()), conversationId, me.getId());
        return new ConversationView(conversationId, subject,
                members(List.of(conversationId)).getOrDefault(conversationId, List.of()), messages, more);
    }

    @Transactional
    public void leave(long accountId, long conversationId) {
        Player me = member(accountId, conversationId);
        jdbc.update("delete from conversation_members where conversation_id = ? and player_id = ?", conversationId,
                me.getId());
        jdbc.update("delete from conversations c where c.id = ? and not exists "
                + "(select 1 from conversation_members cm where cm.conversation_id = c.id)", conversationId);
    }

    /** Looks up the villages and players named in tags, so the client can show names and links. */
    @Transactional(readOnly = true)
    public ResolvedTags resolve(long accountId, long worldId, List<String> coords, List<String> names,
                                List<String> tribeTags) {
        player(accountId, worldId);
        Map<String, VillageTag> villages = new LinkedHashMap<>();
        for (String c : limit(coords)) {
            Matcher m = COORD.matcher(c.strip());
            if (!m.matches()) {
                continue;
            }
            int x = Integer.parseInt(m.group(1));
            int y = Integer.parseInt(m.group(2));
            jdbc.query("""
                    select v.id, v.name, v.x, v.y, v.player_id, p.name from villages v
                    left join players p on p.id = v.player_id where v.world_id = ? and v.x = ? and v.y = ?
                    """, rs -> {
                villages.put(x + "|" + y, new VillageTag(rs.getLong(1), rs.getString(2), rs.getInt(3), rs.getInt(4),
                        rs.getObject(5, Long.class), rs.getString(6)));
            }, worldId, x, y);
        }
        Map<String, PlayerTag> found = new LinkedHashMap<>();
        for (String n : limit(names)) {
            String name = n.strip();
            players.findByName(worldId, name).ifPresent(p ->
                    found.put(name.toLowerCase(Locale.ROOT), new PlayerTag(p.getId(), p.getName())));
        }
        return new ResolvedTags(villages, found, tribes.byTags(worldId, limit(tribeTags)));
    }

    private static List<String> limit(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(v -> v != null && !v.isBlank() && v.length() <= 40).distinct()
                .limit(MAX_TAGS).toList();
    }

    private Map<Long, List<Member>> members(List<Long> conversationIds) {
        Map<Long, List<Member>> out = new LinkedHashMap<>();
        String in = String.join(",", conversationIds.stream().map(id -> "?").toList());
        jdbc.query("select cm.conversation_id, p.id, p.name from conversation_members cm "
                        + "join players p on p.id = cm.player_id where cm.conversation_id in (" + in + ") order by p.name",
                rs -> {
                    out.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                            .add(new Member(rs.getLong(2), rs.getString(3)));
                }, conversationIds.toArray());
        return out;
    }

    private void insertMessage(long conversationId, long authorId, String body, Instant at) {
        jdbc.update("insert into messages (conversation_id, author_player_id, body, created_at) values (?, ?, ?, ?)",
                conversationId, authorId, body, ts(at));
    }

    private static String body(String body) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) {
            throw GameException.badRequest("message_empty");
        }
        if (text.length() > MAX_BODY) {
            throw GameException.badRequest("message_too_long");
        }
        return text;
    }

    private Player player(long accountId, long worldId) {
        return players.findByAccountIdAndWorldId(accountId, worldId)
                .orElseThrow(() -> GameException.notFound("not_joined"));
    }

    /** The account's player in the conversation's world, if it is a member; otherwise "not found". */
    private Player member(long accountId, long conversationId) {
        List<Long> worlds = jdbc.queryForList("select world_id from conversations where id = ?", Long.class,
                conversationId);
        if (worlds.isEmpty()) {
            throw GameException.notFound("conversation_not_found");
        }
        Player me = players.findByAccountIdAndWorldId(accountId, worlds.get(0))
                .orElseThrow(() -> GameException.notFound("conversation_not_found"));
        Integer n = jdbc.queryForObject("select count(*) from conversation_members where conversation_id = ? "
                + "and player_id = ?", Integer.class, conversationId, me.getId());
        if (n == null || n == 0) {
            throw GameException.notFound("conversation_not_found");
        }
        return me;
    }

    private static Timestamp ts(Instant at) {
        return Timestamp.from(at);
    }
}
