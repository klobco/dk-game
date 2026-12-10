package dk.game.admin;

import dk.game.account.Account;
import dk.game.account.AccountRepository;
import dk.game.common.GameException;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Accounts and players as an admin sees them: search, bans, roles, passwords, player names. */
@Service
public class AdminAccountService {

    public static final int PAGE_SIZE = 50;

    private final AccountRepository accounts;
    private final PlayerRepository players;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final AdminLog log;
    private final Clock clock;

    public AdminAccountService(AccountRepository accounts, PlayerRepository players, PasswordEncoder passwordEncoder,
                               JdbcTemplate jdbc, AdminLog log, Clock clock) {
        this.accounts = accounts;
        this.players = players;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
        this.log = log;
        this.clock = clock;
    }

    public record AccountRow(long id, String email, String role, Instant createdAt, boolean banned,
                             Instant bannedUntil, String banReason, String locale, List<String> playerNames) {
    }

    public record PlayerRow(long id, long accountId, String accountEmail, long worldId, String worldName,
                            String name, long villages, long points, Instant createdAt, Instant protectedUntil) {
    }

    public record AccountDetail(AccountRow account, List<PlayerRow> players) {
    }

    public record Overview(long accounts, long bannedAccounts, long admins, long players, long worlds,
                           long accountsLastDay) {
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        Instant now = clock.instant();
        return jdbc.queryForObject("""
                select (select count(*) from accounts),
                       (select count(*) from accounts where banned_at is not null and (banned_until is null or banned_until > ?)),
                       (select count(*) from accounts where role = 'ADMIN'),
                       (select count(*) from players),
                       (select count(*) from worlds),
                       (select count(*) from accounts where created_at > ?)
                """, (rs, i) -> new Overview(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5),
                rs.getLong(6)), Timestamp.from(now), Timestamp.from(now.minus(Duration.ofDays(1))));
    }

    /** Accounts whose email or any player name contains {@code q}, newest first. */
    @Transactional(readOnly = true)
    public List<AccountRow> search(String q, int page) {
        String like = "%" + escape(q == null ? "" : q.strip().toLowerCase(Locale.ROOT)) + "%";
        List<Long> ids = jdbc.queryForList("""
                select a.id from accounts a where a.email like ? escape '\\'
                   or exists (select 1 from players p where p.account_id = a.id and lower(p.name) like ? escape '\\')
                order by a.id desc limit ? offset ?
                """, Long.class, like, like, PAGE_SIZE, Math.max(page, 0) * PAGE_SIZE);
        Map<Long, Account> found = new LinkedHashMap<>();
        accounts.findAllById(ids).forEach(a -> found.put(a.getId(), a));
        return ids.stream().filter(found::containsKey).map(id -> row(found.get(id))).toList();
    }

    @Transactional(readOnly = true)
    public AccountDetail detail(long accountId) {
        Account account = find(accountId);
        return new AccountDetail(row(account), playerRows("p.account_id = ?", accountId, null, 100));
    }

    /** Players of a world whose name contains {@code q}, by points. */
    @Transactional(readOnly = true)
    public List<PlayerRow> players(long worldId, String q) {
        String like = "%" + escape(q == null ? "" : q.strip().toLowerCase(Locale.ROOT)) + "%";
        return playerRows("p.world_id = ? and lower(p.name) like ? escape '\\'", worldId, like, 200);
    }

    @Transactional
    public AccountRow ban(long adminId, long accountId, String reason, Integer days) {
        Account account = editable(adminId, accountId);
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty() || why.length() > 300) {
            throw GameException.badRequest("ban_reason_required");
        }
        if (days != null && (days < 1 || days > 3650)) {
            throw GameException.badRequest("ban_days_invalid");
        }
        Instant now = clock.instant();
        Instant until = days == null ? null : now.plus(Duration.ofDays(days));
        account.ban(now, until, why);
        log.write(adminId, "account_banned", "account", accountId,
                Map.of("reason", why, "until", until == null ? "forever" : until.toString()));
        return row(account);
    }

    @Transactional
    public AccountRow unban(long adminId, long accountId) {
        Account account = find(accountId);
        account.unban();
        log.write(adminId, "account_unbanned", "account", accountId, Map.of());
        return row(account);
    }

    @Transactional
    public AccountRow setRole(long adminId, long accountId, String role) {
        Account account = editable(adminId, accountId);
        if (!Account.ROLE_ADMIN.equals(role) && !Account.ROLE_PLAYER.equals(role)) {
            throw GameException.badRequest("unknown_role");
        }
        String before = account.getRole();
        account.setRole(role);
        log.write(adminId, "account_role", "account", accountId, Map.of("before", before, "after", role));
        return row(account);
    }

    @Transactional
    public void setPassword(long adminId, long accountId, String password) {
        Account account = find(accountId);
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw GameException.badRequest("password_invalid");
        }
        account.setPasswordHash(passwordEncoder.encode(password));
        log.write(adminId, "account_password", "account", accountId, Map.of());
    }

    @Transactional
    public PlayerRow renamePlayer(long adminId, long playerId, String name) {
        Player player = players.findById(playerId).orElseThrow(() -> GameException.notFound("player_not_found"));
        String newName = name == null ? "" : name.strip();
        if (!newName.matches("^[\\p{L}\\p{N} _-]{3,24}$")) {
            throw GameException.badRequest("player_name_invalid");
        }
        if (!newName.equalsIgnoreCase(player.getName()) && players.nameTaken(player.getWorldId(), newName)) {
            throw GameException.conflict("player_name_taken");
        }
        String before = player.getName();
        player.rename(newName);
        players.flush();
        log.write(adminId, "player_renamed", "player", playerId, Map.of("before", before, "after", newName));
        return playerRows("p.id = ?", playerId, null, 1).getFirst();
    }

    /** Admins can't ban themselves or take their own admin role, so a portal never locks out its last admin. */
    private Account editable(long adminId, long accountId) {
        if (adminId == accountId) {
            throw GameException.conflict("cannot_change_own_account");
        }
        return find(accountId);
    }

    private Account find(long accountId) {
        return accounts.findById(accountId).orElseThrow(() -> GameException.notFound("account_not_found"));
    }

    private AccountRow row(Account a) {
        List<String> names = jdbc.queryForList("select p.name || ' (' || w.name || ')' from players p "
                + "join worlds w on w.id = p.world_id where p.account_id = ? order by p.id", String.class, a.getId());
        return new AccountRow(a.getId(), a.getEmail(), a.getRole(), a.getCreatedAt(), a.isBanned(clock.instant()),
                a.getBannedUntil(), a.getBanReason(), a.getLocale(), names);
    }

    private List<PlayerRow> playerRows(String where, long id, String like, int limit) {
        String sql = """
                select p.id, p.account_id, a.email, p.world_id, w.name, p.name,
                       (select count(*) from villages v where v.player_id = p.id),
                       coalesce((select sum(v.points) from villages v where v.player_id = p.id), 0),
                       p.created_at, p.protected_until
                from players p join accounts a on a.id = p.account_id join worlds w on w.id = p.world_id
                where %s order by 8 desc, p.id limit %d
                """.formatted(where, limit);
        Object[] args = like == null ? new Object[] {id} : new Object[] {id, like};
        return jdbc.query(sql, (rs, i) -> new PlayerRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4),
                rs.getString(5), rs.getString(6), rs.getLong(7), rs.getLong(8), rs.getTimestamp(9).toInstant(),
                rs.getTimestamp(10) == null ? null : rs.getTimestamp(10).toInstant()), args);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
