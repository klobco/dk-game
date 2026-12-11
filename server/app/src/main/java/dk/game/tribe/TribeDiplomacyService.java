package dk.game.tribe;

import dk.game.common.GameException;
import dk.game.report.ReportService;
import dk.game.tribe.TribeRole.Permission;
import dk.game.tribe.TribeService.Membership;
import dk.game.tribe.TribeService.TribeRef;
import dk.game.world.Player;
import dk.game.world.WorldService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relations between tribes. Allies and non-aggression pacts need both sides: a diplomat offers one, the other
 * tribe's founder, leaders and diplomats get a report and accept or decline it on their diplomacy tab. Either side
 * can end it at any time. Enemies are one-sided: the other tribe is not told and never sees it. Every member sees
 * the relations of their tribe; only diplomats and up change them. Changes lock both tribe rows in id order.
 */
@Service
public class TribeDiplomacyService {

    public enum Kind { ALLY, NAP, ENEMY }

    private final JdbcTemplate jdbc;
    private final WorldService worlds;
    private final TribeService tribes;
    private final ReportService reports;
    private final Clock clock;

    public TribeDiplomacyService(JdbcTemplate jdbc, WorldService worlds, TribeService tribes, ReportService reports,
                                 Clock clock) {
        this.jdbc = jdbc;
        this.worlds = worlds;
        this.tribes = tribes;
        this.reports = reports;
        this.clock = clock;
    }

    public record Relation(TribeRef tribe, String kind, Instant since) {
    }

    public record Request(TribeRef tribe, String kind, String requestedBy, Instant createdAt) {
    }

    public record Diplomacy(List<Relation> relations, List<Request> incoming, List<Request> outgoing,
                            boolean canEdit) {
    }

    @Transactional(readOnly = true)
    public Diplomacy view(long accountId, long worldId) {
        Player me = worlds.playerIn(accountId, worldId);
        return view(member(me));
    }

    private Diplomacy view(Membership m) {
        List<Relation> relations = jdbc.query("""
                select t.id, t.tag, t.name, r.kind, r.created_at from tribe_relations r
                join tribes t on t.id = r.other_tribe_id where r.tribe_id = ? order by r.kind, lower(t.tag)
                """, (rs, i) -> new Relation(new TribeRef(rs.getLong(1), rs.getString(2), rs.getString(3)),
                rs.getString(4), rs.getTimestamp(5).toInstant()), m.tribeId());
        List<Request> incoming = jdbc.query("""
                select t.id, t.tag, t.name, q.kind, q.requested_by, q.created_at from tribe_relation_requests q
                join tribes t on t.id = q.from_tribe_id where q.to_tribe_id = ? order by q.created_at
                """, (rs, i) -> request(rs), m.tribeId());
        List<Request> outgoing = jdbc.query("""
                select t.id, t.tag, t.name, q.kind, q.requested_by, q.created_at from tribe_relation_requests q
                join tribes t on t.id = q.to_tribe_id where q.from_tribe_id = ? order by q.created_at
                """, (rs, i) -> request(rs), m.tribeId());
        return new Diplomacy(relations, incoming, outgoing, m.role().can(Permission.DIPLOMACY));
    }

    /** The relations of a tribe as it sees them: other tribe id to kind. */
    public Map<Long, Kind> relationsOf(long tribeId) {
        Map<Long, Kind> out = new HashMap<>();
        jdbc.query("select other_tribe_id, kind from tribe_relations where tribe_id = ?",
                rs -> {
                    out.put(rs.getLong(1), Kind.valueOf(rs.getString(2)));
                }, tribeId);
        return out;
    }

    /** Open offers waiting for this tribe's answer. */
    public long incomingCount(long tribeId) {
        Long n = jdbc.queryForObject("select count(*) from tribe_relation_requests where to_tribe_id = ?", Long.class,
                tribeId);
        return n == null ? 0 : n;
    }

    /**
     * Offers an alliance or a pact to the tribe with this tag, or marks it as an enemy. If that tribe has already
     * offered the same, this accepts it.
     */
    @Transactional
    public Diplomacy propose(long accountId, long worldId, String tag, String kindName) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = diplomat(me);
        Kind kind = kind(kindName);
        TribeRef other = tribes.byTags(worldId, List.of(tag == null ? "" : tag.strip())).values().stream()
                .findFirst().orElseThrow(() -> GameException.notFound("tribe_not_found"));
        if (other.id() == m.tribeId()) {
            throw GameException.badRequest("relation_self");
        }
        lock(m.tribeId(), other.id());
        Kind current = relation(m.tribeId(), other.id());
        TribeRef mine = new TribeRef(m.tribeId(), m.tag(), m.name());
        if (kind == Kind.ENEMY) {
            if (current == Kind.ENEMY) {
                throw GameException.conflict("relation_exists");
            }
            if (current != null) {
                throw GameException.conflict("relation_end_first");
            }
            jdbc.update("delete from tribe_relation_requests where from_tribe_id = ? and to_tribe_id = ?",
                    m.tribeId(), other.id());
            insert(m.tribeId(), other.id(), Kind.ENEMY);
            tribes.event(m.tribeId(), "enemy_marked", event(me, other, kind));
            return view(m);
        }
        if (current == kind) {
            throw GameException.conflict("relation_exists");
        }
        if (current == Kind.ALLY || current == Kind.NAP) {
            throw GameException.conflict("relation_end_first");
        }
        String theirs = jdbc.query("select kind from tribe_relation_requests where from_tribe_id = ? "
                + "and to_tribe_id = ?", rs -> rs.next() ? rs.getString(1) : null, other.id(), m.tribeId());
        if (kind.name().equals(theirs)) {
            accept(me, m, mine, other, kind);
            return view(m);
        }
        jdbc.update("""
                insert into tribe_relation_requests (from_tribe_id, to_tribe_id, kind, requested_by, created_at)
                values (?, ?, ?, ?, ?) on conflict (from_tribe_id, to_tribe_id)
                do update set kind = excluded.kind, requested_by = excluded.requested_by,
                  created_at = excluded.created_at
                """, m.tribeId(), other.id(), kind.name(), me.getName(), ts(clock.instant()));
        tribes.event(m.tribeId(), "relation_offered", event(me, other, kind));
        notifyLeaders(worldId, other.id(), "diplomacy_requested", mine, kind, me.getName());
        return view(m);
    }

    @Transactional
    public Diplomacy accept(long accountId, long worldId, long fromTribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = diplomat(me);
        lock(m.tribeId(), fromTribeId);
        String kind = jdbc.query("select kind from tribe_relation_requests where from_tribe_id = ? and to_tribe_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, fromTribeId, m.tribeId());
        if (kind == null) {
            throw GameException.notFound("request_not_found");
        }
        accept(me, m, new TribeRef(m.tribeId(), m.tag(), m.name()), ref(fromTribeId), Kind.valueOf(kind));
        return view(m);
    }

    private void accept(Player me, Membership m, TribeRef mine, TribeRef other, Kind kind) {
        jdbc.update("delete from tribe_relation_requests where (from_tribe_id = ? and to_tribe_id = ?) "
                + "or (from_tribe_id = ? and to_tribe_id = ?)", m.tribeId(), other.id(), other.id(), m.tribeId());
        // A mutual relation replaces whatever either side had marked before (an enemy mark included).
        jdbc.update("delete from tribe_relations where (tribe_id = ? and other_tribe_id = ?) "
                + "or (tribe_id = ? and other_tribe_id = ?)", m.tribeId(), other.id(), other.id(), m.tribeId());
        insert(m.tribeId(), other.id(), kind);
        insert(other.id(), m.tribeId(), kind);
        tribes.event(m.tribeId(), "relation_started", event(me, other, kind));
        tribes.event(other.id(), "relation_started", event(me, mine, kind));
        notifyLeaders(me.getWorldId(), other.id(), "diplomacy_accepted", mine, kind, me.getName());
    }

    @Transactional
    public Diplomacy decline(long accountId, long worldId, long fromTribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = diplomat(me);
        String kind = jdbc.query("delete from tribe_relation_requests where from_tribe_id = ? and to_tribe_id = ? "
                + "returning kind", rs -> rs.next() ? rs.getString(1) : null, fromTribeId, m.tribeId());
        if (kind == null) {
            throw GameException.notFound("request_not_found");
        }
        notifyLeaders(worldId, fromTribeId, "diplomacy_declined", new TribeRef(m.tribeId(), m.tag(), m.name()),
                Kind.valueOf(kind), me.getName());
        return view(m);
    }

    @Transactional
    public Diplomacy cancel(long accountId, long worldId, long toTribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = diplomat(me);
        if (jdbc.update("delete from tribe_relation_requests where from_tribe_id = ? and to_tribe_id = ?",
                m.tribeId(), toTribeId) == 0) {
            throw GameException.notFound("request_not_found");
        }
        return view(m);
    }

    /** Ends a relation. Allies and pacts end for both tribes (the other is told); an enemy mark just goes away. */
    @Transactional
    public Diplomacy end(long accountId, long worldId, long otherTribeId) {
        Player me = worlds.playerIn(accountId, worldId);
        Membership m = diplomat(me);
        lock(m.tribeId(), otherTribeId);
        Kind kind = relation(m.tribeId(), otherTribeId);
        if (kind == null) {
            throw GameException.notFound("relation_not_found");
        }
        TribeRef other = ref(otherTribeId);
        TribeRef mine = new TribeRef(m.tribeId(), m.tag(), m.name());
        jdbc.update("delete from tribe_relations where tribe_id = ? and other_tribe_id = ?", m.tribeId(), otherTribeId);
        if (kind == Kind.ENEMY) {
            tribes.event(m.tribeId(), "enemy_cleared", event(me, other, kind));
            return view(m);
        }
        jdbc.update("delete from tribe_relations where tribe_id = ? and other_tribe_id = ? and kind = ?", otherTribeId,
                m.tribeId(), kind.name());
        tribes.event(m.tribeId(), "relation_ended", event(me, other, kind));
        tribes.event(otherTribeId, "relation_ended", event(me, mine, kind));
        notifyLeaders(worldId, otherTribeId, "diplomacy_ended", mine, kind, me.getName());
        return view(m);
    }

    // ---- Helpers ----

    /** A report to the founder, leaders and diplomats of a tribe. */
    private void notifyLeaders(long worldId, long tribeId, String reportKind, TribeRef from, Kind kind, String by) {
        List<Long> leaders = jdbc.queryForList("select player_id from tribe_members where tribe_id = ? "
                + "and role in ('FOUNDER', 'LEADER', 'DIPLOMAT')", Long.class, tribeId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tribe", from);
        data.put("relation", kind.name());
        data.put("by", by);
        Instant now = clock.instant();
        for (long playerId : leaders) {
            reports.create(worldId, playerId, reportKind, now, data);
        }
    }

    private static Map<String, Object> event(Player me, TribeRef other, Kind kind) {
        return Map.of("by", me.getName(), "tribe", other.tag(), "relation", kind.name());
    }

    private void insert(long tribeId, long otherId, Kind kind) {
        jdbc.update("insert into tribe_relations (tribe_id, other_tribe_id, kind, created_at) values (?, ?, ?, ?)",
                tribeId, otherId, kind.name(), ts(clock.instant()));
    }

    private Kind relation(long tribeId, long otherId) {
        String kind = jdbc.query("select kind from tribe_relations where tribe_id = ? and other_tribe_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, tribeId, otherId);
        return kind == null ? null : Kind.valueOf(kind);
    }

    private void lock(long a, long b) {
        Integer n = jdbc.query("select count(*) from (select id from tribes where id in (?, ?) order by id for update) l",
                rs -> rs.next() ? rs.getInt(1) : 0, Math.min(a, b), Math.max(a, b));
        if (n == null || n < 2) {
            throw GameException.notFound("tribe_not_found");
        }
    }

    private TribeRef ref(long tribeId) {
        return jdbc.query("select id, tag, name from tribes where id = ?", rs -> rs.next()
                ? new TribeRef(rs.getLong(1), rs.getString(2), rs.getString(3)) : null, tribeId);
    }

    private static Request request(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Request(new TribeRef(rs.getLong(1), rs.getString(2), rs.getString(3)), rs.getString(4),
                rs.getString(5), rs.getTimestamp(6).toInstant());
    }

    private Membership member(Player me) {
        return tribes.membership(me.getId()).orElseThrow(() -> GameException.notFound("not_in_tribe"));
    }

    private Membership diplomat(Player me) {
        Membership m = member(me);
        if (!m.role().can(Permission.DIPLOMACY)) {
            throw new GameException(HttpStatus.FORBIDDEN, "tribe_forbidden");
        }
        return m;
    }

    private static Kind kind(String value) {
        try {
            return Kind.valueOf(value == null ? "" : value.strip().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw GameException.badRequest("relation_invalid");
        }
    }

    private static Timestamp ts(Instant at) {
        return Timestamp.from(at);
    }
}
