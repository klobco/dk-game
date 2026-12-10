package dk.game.account;

import dk.game.admin.AdminBootstrap;
import dk.game.common.GameException;
import java.time.Clock;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final AdminBootstrap admins;

    public AccountService(AccountRepository accounts, PasswordEncoder passwordEncoder, Clock clock,
                          AdminBootstrap admins) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.admins = admins;
    }

    @Transactional
    public Account register(String email, String password, String locale) {
        String normalized = normalizeEmail(email);
        if (accounts.existsByEmail(normalized)) {
            throw GameException.conflict("email_taken");
        }
        Account account = new Account(normalized, passwordEncoder.encode(password), locale, clock.instant());
        if (admins.isListed(normalized)) {
            account.setRole(Account.ROLE_ADMIN);
        }
        return accounts.save(account);
    }

    @Transactional(readOnly = true)
    public Account get(long accountId) {
        return accounts.findById(accountId).orElseThrow(() -> GameException.notFound("account_not_found"));
    }

    @Transactional
    public Account changeLocale(long accountId, String locale) {
        Account account = get(accountId);
        account.setLocale(locale);
        return account;
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
