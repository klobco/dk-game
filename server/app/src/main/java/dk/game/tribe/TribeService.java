package dk.game.tribe;

import dk.game.common.GameException;
import dk.game.config.BalanceConfigs;
import dk.game.tribe.TribeRole.Permission;
import dk.game.world.Player;
import dk.game.world.World;
import dk.game.world.WorldService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tribes of one world: founding, members and their roles, invites and applications, and the tribe's event log.
 * Plain SQL like the messages. Every change to who is in a tribe locks the tribe row first, so the member cap and
 * the founder rules hold when two players act at once.
 */
@Service
public class TribeService {

    public static final int EVENTS_PAGE = 30;
    public static final int MAX_DESCRIPTION = 5_000;
    public static final int MAX_APPLICATION = 500;
    public static final int RANKING_PAGE = 50;

    private static final Pattern TAG = Pattern.compile("^[\\p{L}\\p{N}._\\-*!?#&+()]{1,6}$");
    private static final Pattern NAME = Pattern.compile("^[^\\p{Cntrl}\\[\\]]{3,40}$");

    private final JdbcTemplate jdbc;
    private final WorldService worlds;
    private final BalanceConfigs balance;
    private final JsonMapper json;
    private final Clock clock;

    public TribeService(JdbcTemplate jdbc, WorldService worlds, BalanceConfigs balance, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.worlds = worlds;
        this.balance = balance;
        this.json = json;
        this.clock = clock;
    }

    // ---- Views ----

    public record TribeRef(long id, String tag, String name) {
    }

    public record TribeInfo(long id, String name, String tag, String description, String announcement,
                            boolean applicationsOpen, int memberCount, int maxMembers, long points, long rank,
                            Instant createdAt) {
    }

    public record MemberView(long playerId, String name, String role, long points, long villages, Instant joinedAt) {
    }

    public record InviteView(long playerId, String playerName, String invitedBy, Instant createdAt) {
    }

    public record ApplicationView(long playerId, String playerName, long points, String text, Instant createdAt) {
    }

    public record MyInvite(long tribeId, String tag, String name, String invitedBy, Instant createdAt) {
    }

    public record MyApplication(long tribeId, String tag, String name, Instant createdAt) {
    }

    public record EventView(long id, String kind, Map<String, Object> data, Instant happenedAt) {
    }

    /**
     * Everything the tribe screens need. Without a tribe only {@code myInvites} and {@code myApplications} are
     * filled. Invites and applications of the tribe are only shown to roles that may invite.
     */
    public record Home(TribeInfo tribe, String role, List<String> permissions, List<MemberView> members,
                       List<InviteView> invites, List<ApplicationView> applications, List<EventView> events,
                       boolean moreEvents, List<MyInvite> myInvites, List<MyApplication> myApplications) {
    }

    public record EventsPage(List<EventView> events, boolean more) {
    }

    /** A tribe as every player of the world sees it. */
    public record Profile(long id, String tag, String name, String description, int memberCount, long points,
                          long rank, Instant createdAt, boolean applicationsOpen, boolean mine, boolean canApply,
                          boolean applied, boolean invited, List<MemberView> members) {
    }

    public record RankingEntry(long rank, long tribeId, String tag, String name, long members, long points) {
    }

    public record Ranking(int page, int pageSize, long total, RankingEntry mine, List<RankingEntry> tribes) {
    }

    /** A player's membership, used by other services (map, profiles, messages). */
    public record Membership(long tribeId, String tag, String name, TribeRole role) {
    }

    // ---- Reading ----

    @Transactional(readOnly = true)
    public Home home(long accountId, long worldId) {
        Player me = worlds.playerIn(accountId, worldId);
        return home(me);
    }

    private Home home(Player me) {
        Optional<Membership> m = membership(me.getId());
        if (m.isEmpty()) {
            return new Home(null, null, List.of(), List.of(), List.of(), List.of(), List.of(), false,
                    myInvites(me.getId()), myApplications(me.getId()));
        }
        long tribeId = m.get().tribeId();
        TribeRole role = m.get().role();
        List<MemberView> members = members(tribeId);
        boolean invite = role.can(Permission.INVITE);
        EventsPage events = events(tribeId, null);
        return new Home(info(tribeId, me.getWorldId(), members), role.name(), role.permissions(), members,
                invite ? invites(tribeId) : List.of(), invite ? applications(tribeId) : List.of(), events.events(),
                events.more(), List.of(), List.of());
    }

    @Transactional(readOnly = true)
    public EventsPage events(long accountId, long worldId, Long beforeId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = requireMember(me);
        return events(m.tribeId(), beforeId);
    }

    @Transactional(readOnly = true)
    public Profile profile(long accountId, long worldId, long tribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        TribeRef ref = ref(tribeId).filter(r -> worldOf(r.id()) == worldId)
                .orElseThrow(() -> GameException.notFound("tribe_not_found"));
        List<MemberView> members = members(tribeId);
        TribeInfo info = info(tribeId, worldId, members);
        Optional<Membership> mine = membership(me.getId());
        boolean applied = exists("select count(*) from tribe_applications where tribe_id = ? and player_id = ?",
                tribeId, me.getId());
        boolean invited = exists("select count(*) from tribe_invites where tribe_id = ? and player_id = ?",
                tribeId, me.getId());
        boolean canApply = mine.isEmpty() && info.applicationsOpen() && !applied && !invited
                && info.memberCount() < info.maxMembers();
        return new Profile(ref.id(), ref.tag(), ref.name(), info.description(), info.memberCount(), info.points(),
                info.rank(), info.createdAt(), info.applicationsOpen(),
                mine.map(x -> x.tribeId() == tribeId).orElse(false), canApply, applied, invited, members);
    }

    @Transactional(readOnly = true)
    public Ranking ranking(long accountId, long worldId, int page) {
        if (page < 0) {
            throw GameException.badRequest("invalid_input");
        }
        Player me = worlds.playerIn(accountId, worldId);
        List<RankingEntry> all = allRanked(worldId);
        int from = Math.min(all.size(), page * RANKING_PAGE);
        int to = Math.min(all.size(), from + RANKING_PAGE);
        Long myTribe = membership(me.getId()).map(Membership::tribeId).orElse(null);
        RankingEntry mine = all.stream().filter(e -> myTribe != null && e.tribeId() == myTribe).findFirst()
                .orElse(null);
        return new Ranking(page, RANKING_PAGE, all.size(), mine, all.subList(from, to));
    }

    /** The player's tribe and role, if any. */
    public Optional<Membership> membership(long playerId) {
        return jdbc.query("""
                select t.id, t.tag, t.name, tm.role from tribe_members tm join tribes t on t.id = tm.tribe_id
                where tm.player_id = ?
                """, rs -> rs.next() ? Optional.of(new Membership(rs.getLong(1), rs.getString(2), rs.getString(3),
                TribeRole.valueOf(rs.getString(4)))) : Optional.empty(), playerId);
    }

    /** Tribes of the given players, keyed by player id (players without a tribe are left out). */
    public Map<Long, TribeRef> tribesOf(List<Long> playerIds) {
        Map<Long, TribeRef> out = new LinkedHashMap<>();
        if (playerIds.isEmpty()) {
            return out;
        }
        String in = String.join(",", playerIds.stream().map(id -> "?").toList());
        jdbc.query("select tm.player_id, t.id, t.tag, t.name from tribe_members tm join tribes t on t.id = tm.tribe_id "
                        + "where tm.player_id in (" + in + ")",
                rs -> {
                    out.put(rs.getLong(1), new TribeRef(rs.getLong(2), rs.getString(3), rs.getString(4)));
                }, playerIds.toArray());
        return out;
    }

    /** Looks tribes up by tag for message tags; keys are the lower-case tags. */
    public Map<String, TribeRef> byTags(long worldId, List<String> tags) {
        Map<String, TribeRef> out = new LinkedHashMap<>();
        for (String tag : tags) {
            jdbc.query("select id, tag, name from tribes where world_id = ? and lower(tag) = lower(?)", rs -> {
                out.put(tag.toLowerCase(), new TribeRef(rs.getLong(1), rs.getString(2), rs.getString(3)));
            }, worldId, tag.strip());
        }
        return out;
    }

    /**
     * Things waiting for the player in the tribe screens: invites while they have no tribe; otherwise unread forum
     * threads they may see, applications for those who may accept them and alliance or pact offers for diplomats.
     */
    public long notices(long playerId) {
        Optional<Membership> m = membership(playerId);
        if (m.isEmpty()) {
            return count("select count(*) from tribe_invites where player_id = ?", playerId);
        }
        long n = unreadThreads(playerId, m.get());
        if (m.get().role().can(Permission.INVITE)) {
            n += count("select count(*) from tribe_applications where tribe_id = ?", m.get().tribeId());
        }
        if (m.get().role().can(Permission.DIPLOMACY)) {
            n += count("select count(*) from tribe_relation_requests where to_tribe_id = ?", m.get().tribeId());
        }
        return n;
    }

    /** Forum threads in forums the member may read with posts newer than their last visit (or than joining). */
    public long unreadThreads(long playerId, Membership m) {
        return count("""
                select count(*) from tribe_threads th join tribe_forums f on f.id = th.forum_id
                join tribe_members tm on tm.player_id = ? and tm.tribe_id = f.tribe_id
                left join tribe_thread_reads r on r.thread_id = th.id and r.player_id = tm.player_id
                where f.tribe_id = ? and f.min_role in (%s)
                  and th.last_post_at > coalesce(r.read_at, tm.joined_at)
                """.formatted(visibleRoles(m.role())), playerId, m.tribeId());
    }

    /** SQL list of the forum roles a member of {@code role} may read, e.g. 'MEMBER','RECRUIT'. */
    public static String visibleRoles(TribeRole role) {
        StringBuilder out = new StringBuilder();
        for (TribeRole r : TribeRole.values()) {
            if (role.atLeast(r)) {
                out.append(out.isEmpty() ? "" : ",").append('\'').append(r.name()).append('\'');
            }
        }
        return out.toString();
    }

    // ---- Founding and leaving ----

    @Transactional
    public Home found(long accountId, long worldId, String name, String tag) {
        Player me = worlds.playerIn(accountId, worldId);
        String n = name(name);
        String t = tag(tag);
        if (membership(me.getId()).isPresent()) {
            throw GameException.conflict("already_in_tribe");
        }
        checkUnique(worldId, n, t, null);
        Instant now = clock.instant();
        Long id;
        try {
            id = jdbc.queryForObject("insert into tribes (world_id, name, tag, created_at) values (?, ?, ?, ?) "
                    + "returning id", Long.class, worldId, n, t, ts(now));
            jdbc.update("insert into tribe_members (player_id, tribe_id, role, joined_at) values (?, ?, 'FOUNDER', ?)",
                    me.getId(), id, ts(now));
        } catch (DuplicateKeyException e) {
            throw GameException.conflict("already_in_tribe");
        }
        clearPending(me.getId());
        jdbc.update("insert into tribe_forums (tribe_id, default_key, min_role, position) values "
                + "(?, 'general', 'RECRUIT', 1), (?, 'important', 'MEMBER', 2), (?, 'hidden', 'TRUSTED', 3)", id, id, id);
        event(id, "founded", Map.of("player", me.getName()));
        return home(me);
    }

    @Transactional
    public Home leave(long accountId, long worldId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = requireMember(me);
        lockTribe(m.tribeId());
        int others = (int) count("select count(*) from tribe_members where tribe_id = ? and player_id <> ?",
                m.tribeId(), me.getId());
        if (others == 0) {
            delete(m.tribeId());
            return home(me);
        }
        if (m.role() == TribeRole.FOUNDER) {
            throw GameException.conflict("founder_must_hand_over");
        }
        jdbc.update("delete from tribe_members where player_id = ?", me.getId());
        event(m.tribeId(), "left", Map.of("player", me.getName()));
        return home(me);
    }

    @Transactional
    public Home dissolve(long accountId, long worldId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.DISSOLVE);
        lockTribe(m.tribeId());
        delete(m.tribeId());
        return home(me);
    }

    private void delete(long tribeId) {
        jdbc.update("delete from tribes where id = ?", tribeId);
    }

    // ---- Managing ----

    @Transactional
    public Home updateProfile(long accountId, long worldId, String name, String tag, String description) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.MANAGE);
        String n = name(name);
        String t = tag(tag);
        String d = text(description, MAX_DESCRIPTION);
        checkUnique(worldId, n, t, m.tribeId());
        jdbc.update("update tribes set name = ?, tag = ?, description = ? where id = ?", n, t, d, m.tribeId());
        if (!n.equals(m.name()) || !t.equals(m.tag())) {
            event(m.tribeId(), "renamed", Map.of("by", me.getName(), "name", n, "tag", t));
        }
        return home(me);
    }

    @Transactional
    public Home updateAnnouncement(long accountId, long worldId, String announcement) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.MANAGE);
        jdbc.update("update tribes set announcement = ? where id = ?", text(announcement, MAX_DESCRIPTION),
                m.tribeId());
        return home(me);
    }

    @Transactional
    public Home updateRecruitment(long accountId, long worldId, boolean applicationsOpen) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.MANAGE);
        jdbc.update("update tribes set applications_open = ? where id = ?", applicationsOpen, m.tribeId());
        if (!applicationsOpen) {
            jdbc.update("delete from tribe_applications where tribe_id = ?", m.tribeId());
        }
        return home(me);
    }

    /**
     * Gives a member another role. Leaders change the roles of members below them and can make others leaders
     * too; only the founder hands on the founder role, and then becomes a leader.
     */
    @Transactional
    public Home setRole(long accountId, long worldId, long playerId, String roleName) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.MANAGE);
        TribeRole role = TribeRole.parse(roleName);
        if (role == null) {
            throw GameException.badRequest("tribe_role_invalid");
        }
        if (playerId == me.getId()) {
            throw GameException.conflict("tribe_own_role");
        }
        lockTribe(m.tribeId());
        TribeRole current = roleIn(m.tribeId(), playerId);
        if (!m.role().above(current) || !m.role().atLeast(role)) {
            throw forbidden();
        }
        if (role == TribeRole.FOUNDER) {
            jdbc.update("update tribe_members set role = 'LEADER' where player_id = ?", me.getId());
        }
        jdbc.update("update tribe_members set role = ? where player_id = ?", role.name(), playerId);
        event(m.tribeId(), "role_changed", Map.of("by", me.getName(), "player", playerName(playerId),
                "role", role.name()));
        return home(me);
    }

    @Transactional
    public Home kick(long accountId, long worldId, long playerId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.MANAGE);
        lockTribe(m.tribeId());
        TribeRole current = roleIn(m.tribeId(), playerId);
        if (!m.role().above(current)) {
            throw forbidden();
        }
        jdbc.update("delete from tribe_members where player_id = ?", playerId);
        event(m.tribeId(), "kicked", Map.of("by", me.getName(), "player", playerName(playerId)));
        return home(me);
    }

    // ---- Invites and applications ----

    @Transactional
    public Home invite(long accountId, long worldId, String playerName) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.INVITE);
        long target = jdbc.query("select id from players where world_id = ? and lower(name) = lower(?)",
                rs -> rs.next() ? rs.getLong(1) : -1L, worldId, playerName == null ? "" : playerName.strip());
        if (target < 0) {
            throw GameException.notFound("player_not_found");
        }
        if (membership(target).map(x -> x.tribeId() == m.tribeId()).orElse(false)) {
            throw GameException.conflict("already_member");
        }
        lockTribe(m.tribeId());
        checkRoom(m.tribeId(), worldId, true);
        if (exists("select count(*) from tribe_invites where tribe_id = ? and player_id = ?", m.tribeId(), target)) {
            throw GameException.conflict("already_invited");
        }
        jdbc.update("insert into tribe_invites (tribe_id, player_id, invited_by, created_at) values (?, ?, ?, ?)",
                m.tribeId(), target, me.getId(), ts(clock.instant()));
        event(m.tribeId(), "invited", Map.of("by", me.getName(), "player", playerName(target)));
        return home(me);
    }

    @Transactional
    public Home cancelInvite(long accountId, long worldId, long playerId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.INVITE);
        if (jdbc.update("delete from tribe_invites where tribe_id = ? and player_id = ?", m.tribeId(), playerId) == 0) {
            throw GameException.notFound("invite_not_found");
        }
        event(m.tribeId(), "invite_cancelled", Map.of("by", me.getName(), "player", playerName(playerId)));
        return home(me);
    }

    @Transactional
    public Home acceptInvite(long accountId, long worldId, long tribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        lockTribe(tribeId);
        if (!exists("select count(*) from tribe_invites where tribe_id = ? and player_id = ?", tribeId, me.getId())) {
            throw GameException.notFound("invite_not_found");
        }
        join(me.getId(), tribeId, worldId);
        event(tribeId, "joined", Map.of("player", me.getName()));
        return home(me);
    }

    @Transactional
    public Home declineInvite(long accountId, long worldId, long tribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        if (jdbc.update("delete from tribe_invites where tribe_id = ? and player_id = ?", tribeId, me.getId()) == 0) {
            throw GameException.notFound("invite_not_found");
        }
        event(tribeId, "invite_declined", Map.of("player", me.getName()));
        return home(me);
    }

    @Transactional
    public Profile apply(long accountId, long worldId, long tribeId, String text) {
        Player me = worlds.playerIn(accountId, worldId);
        String body = text(text, MAX_APPLICATION);
        if (membership(me.getId()).isPresent()) {
            throw GameException.conflict("already_in_tribe");
        }
        ref(tribeId).filter(r -> worldOf(r.id()) == worldId)
                .orElseThrow(() -> GameException.notFound("tribe_not_found"));
        lockTribe(tribeId);
        Boolean open = jdbc.queryForObject("select applications_open from tribes where id = ?", Boolean.class, tribeId);
        if (!Boolean.TRUE.equals(open)) {
            throw GameException.conflict("applications_closed");
        }
        checkRoom(tribeId, worldId, false);
        try {
            jdbc.update("insert into tribe_applications (tribe_id, player_id, text, created_at) values (?, ?, ?, ?)",
                    tribeId, me.getId(), body, ts(clock.instant()));
        } catch (DuplicateKeyException e) {
            throw GameException.conflict("already_applied");
        }
        return profile(accountId, worldId, tribeId);
    }

    @Transactional
    public Profile withdraw(long accountId, long worldId, long tribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        if (jdbc.update("delete from tribe_applications where tribe_id = ? and player_id = ?", tribeId,
                me.getId()) == 0) {
            throw GameException.notFound("application_not_found");
        }
        return profile(accountId, worldId, tribeId);
    }

    @Transactional
    public Home acceptApplication(long accountId, long worldId, long playerId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.INVITE);
        lockTribe(m.tribeId());
        if (!exists("select count(*) from tribe_applications where tribe_id = ? and player_id = ?", m.tribeId(),
                playerId)) {
            throw GameException.notFound("application_not_found");
        }
        join(playerId, m.tribeId(), worldId);
        event(m.tribeId(), "joined", Map.of("player", playerName(playerId), "by", me.getName()));
        return home(me);
    }

    @Transactional
    public Home rejectApplication(long accountId, long worldId, long playerId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = require(me, Permission.INVITE);
        if (jdbc.update("delete from tribe_applications where tribe_id = ? and player_id = ?", m.tribeId(),
                playerId) == 0) {
            throw GameException.notFound("application_not_found");
        }
        return home(me);
    }

    // ---- Helpers ----

    private void join(long playerId, long tribeId, long worldId) {
        checkRoom(tribeId, worldId, false);
        try {
            jdbc.update("insert into tribe_members (player_id, tribe_id, role, joined_at) values (?, ?, 'RECRUIT', ?)",
                    playerId, tribeId, ts(clock.instant()));
        } catch (DuplicateKeyException e) {
            throw GameException.conflict("already_in_tribe");
        }
        clearPending(playerId);
    }

    /** Once in a tribe, a player's other invites and applications are void. */
    private void clearPending(long playerId) {
        jdbc.update("delete from tribe_invites where player_id = ?", playerId);
        jdbc.update("delete from tribe_applications where player_id = ?", playerId);
    }

    /** Refuses when the tribe is full; with {@code countInvites}, open invites take a place too. */
    private void checkRoom(long tribeId, long worldId, boolean countInvites) {
        long members = count("select count(*) from tribe_members where tribe_id = ?", tribeId);
        if (countInvites) {
            members += count("select count(*) from tribe_invites where tribe_id = ?", tribeId);
        }
        if (members >= maxMembers(worldId)) {
            throw GameException.conflict("tribe_full");
        }
    }

    private int maxMembers(long worldId) {
        World world = worlds.getWorld(worldId);
        return balance.get(world.getConfigVersion()).tribes().maxMembers();
    }

    private Membership requireMember(Player me) {
        return membership(me.getId()).orElseThrow(() -> GameException.notFound("not_in_tribe"));
    }

    private Membership require(Player me, Permission permission) {
        Membership m = requireMember(me);
        if (!m.role().can(permission)) {
            throw forbidden();
        }
        return m;
    }

    private TribeRole roleIn(long tribeId, long playerId) {
        String role = jdbc.query("select role from tribe_members where tribe_id = ? and player_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, tribeId, playerId);
        if (role == null) {
            throw GameException.notFound("member_not_found");
        }
        return TribeRole.valueOf(role);
    }

    private void lockTribe(long tribeId) {
        Long id = jdbc.query("select id from tribes where id = ? for update", rs -> rs.next() ? rs.getLong(1) : null,
                tribeId);
        if (id == null) {
            throw GameException.notFound("tribe_not_found");
        }
    }

    private void checkUnique(long worldId, String name, String tag, Long except) {
        long self = except == null ? -1 : except;
        if (exists("select count(*) from tribes where world_id = ? and lower(name) = lower(?) and id <> ?", worldId,
                name, self)) {
            throw GameException.conflict("tribe_name_taken");
        }
        if (exists("select count(*) from tribes where world_id = ? and lower(tag) = lower(?) and id <> ?", worldId,
                tag, self)) {
            throw GameException.conflict("tribe_tag_taken");
        }
    }

    private Optional<TribeRef> ref(long tribeId) {
        return jdbc.query("select id, tag, name from tribes where id = ?", rs -> rs.next()
                ? Optional.of(new TribeRef(rs.getLong(1), rs.getString(2), rs.getString(3))) : Optional.empty(), tribeId);
    }

    private long worldOf(long tribeId) {
        Long w = jdbc.queryForObject("select world_id from tribes where id = ?", Long.class, tribeId);
        return w == null ? -1 : w;
    }

    private TribeInfo info(long tribeId, long worldId, List<MemberView> members) {
        long points = members.stream().mapToLong(MemberView::points).sum();
        long rank = allRanked(worldId).stream().filter(e -> e.tribeId() == tribeId).map(RankingEntry::rank)
                .findFirst().orElse(0L);
        return jdbc.queryForObject("select name, tag, description, announcement, applications_open, created_at "
                        + "from tribes where id = ?",
                (rs, i) -> new TribeInfo(tribeId, rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getBoolean(5), members.size(), maxMembers(worldId), points, rank,
                        rs.getTimestamp(6).toInstant()), tribeId);
    }

    private List<RankingEntry> allRanked(long worldId) {
        List<RankingEntry> out = new ArrayList<>();
        jdbc.query("""
                select t.id, t.tag, t.name,
                  (select count(*) from tribe_members m where m.tribe_id = t.id) as members,
                  (select coalesce(sum(v.points), 0) from tribe_members m join villages v on v.player_id = m.player_id
                   where m.tribe_id = t.id) as points
                from tribes t where t.world_id = ? order by points desc, t.id asc
                """, rs -> {
            out.add(new RankingEntry(out.size() + 1, rs.getLong(1), rs.getString(2), rs.getString(3),
                    rs.getLong(4), rs.getLong(5)));
        }, worldId);
        return out;
    }

    private List<MemberView> members(long tribeId) {
        return jdbc.query("""
                select tm.player_id, p.name, tm.role, tm.joined_at,
                  (select coalesce(sum(v.points), 0) from villages v where v.player_id = tm.player_id) as points,
                  (select count(*) from villages v where v.player_id = tm.player_id) as villages
                from tribe_members tm join players p on p.id = tm.player_id
                where tm.tribe_id = ? order by points desc, p.id asc
                """, (rs, i) -> new MemberView(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(5),
                rs.getLong(6), rs.getTimestamp(4).toInstant()), tribeId);
    }

    private List<InviteView> invites(long tribeId) {
        return jdbc.query("""
                select i.player_id, p.name, b.name, i.created_at from tribe_invites i
                join players p on p.id = i.player_id left join players b on b.id = i.invited_by
                where i.tribe_id = ? order by i.created_at, i.player_id
                """, (rs, i) -> new InviteView(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getTimestamp(4).toInstant()), tribeId);
    }

    private List<ApplicationView> applications(long tribeId) {
        return jdbc.query("""
                select a.player_id, p.name, a.text, a.created_at,
                  (select coalesce(sum(v.points), 0) from villages v where v.player_id = a.player_id)
                from tribe_applications a join players p on p.id = a.player_id
                where a.tribe_id = ? order by a.created_at, a.player_id
                """, (rs, i) -> new ApplicationView(rs.getLong(1), rs.getString(2), rs.getLong(5), rs.getString(3),
                rs.getTimestamp(4).toInstant()), tribeId);
    }

    private List<MyInvite> myInvites(long playerId) {
        return jdbc.query("""
                select t.id, t.tag, t.name, b.name, i.created_at from tribe_invites i
                join tribes t on t.id = i.tribe_id left join players b on b.id = i.invited_by
                where i.player_id = ? order by i.created_at
                """, (rs, i) -> new MyInvite(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getTimestamp(5).toInstant()), playerId);
    }

    private List<MyApplication> myApplications(long playerId) {
        return jdbc.query("""
                select t.id, t.tag, t.name, a.created_at from tribe_applications a join tribes t on t.id = a.tribe_id
                where a.player_id = ? order by a.created_at
                """, (rs, i) -> new MyApplication(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getTimestamp(4).toInstant()), playerId);
    }

    private EventsPage events(long tribeId, Long beforeId) {
        String sql = "select id, kind, data, happened_at from tribe_events where tribe_id = ? "
                + (beforeId == null ? "" : "and id < " + beforeId.longValue() + " ")
                + "order by happened_at desc, id desc limit ?";
        @SuppressWarnings("unchecked")
        List<EventView> rows = jdbc.query(sql, (rs, i) -> new EventView(rs.getLong(1), rs.getString(2),
                json.readValue(rs.getString(3), Map.class), rs.getTimestamp(4).toInstant()), tribeId, EVENTS_PAGE + 1);
        boolean more = rows.size() > EVENTS_PAGE;
        return new EventsPage(more ? rows.subList(0, EVENTS_PAGE) : rows, more);
    }

    /** Writes a line to the tribe's event log. */
    public void event(long tribeId, String kind, Map<String, Object> data) {
        jdbc.update("insert into tribe_events (tribe_id, kind, data, happened_at) values (?, ?, ?, ?)", tribeId, kind,
                json.writeValueAsString(data), ts(clock.instant()));
    }

    private String playerName(long playerId) {
        return jdbc.query("select name from players where id = ?", rs -> rs.next() ? rs.getString(1) : "?", playerId);
    }

    private static GameException forbidden() {
        return new GameException(HttpStatus.FORBIDDEN, "tribe_forbidden");
    }

    private static String name(String value) {
        String n = value == null ? "" : value.strip();
        if (!NAME.matcher(n).matches()) {
            throw GameException.badRequest("tribe_name_invalid");
        }
        return n;
    }

    private static String tag(String value) {
        String t = value == null ? "" : value.strip();
        if (!TAG.matcher(t).matches()) {
            throw GameException.badRequest("tribe_tag_invalid");
        }
        return t;
    }

    private static String text(String value, int max) {
        String t = value == null ? "" : value.strip();
        if (t.length() > max) {
            throw GameException.badRequest("text_too_long");
        }
        return t;
    }

    private boolean exists(String sql, Object... args) {
        return count(sql, args) > 0;
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private static Timestamp ts(Instant at) {
        return Timestamp.from(at);
    }
}
