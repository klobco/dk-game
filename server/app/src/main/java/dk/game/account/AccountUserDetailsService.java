package dk.game.account;

import java.util.Locale;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountUserDetailsService implements UserDetailsService {

    private final AccountRepository accounts;
    private final java.time.Clock clock;

    public AccountUserDetailsService(AccountRepository accounts, java.time.Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return accounts.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .map(a -> AccountPrincipal.from(a, clock.instant()))
                .orElseThrow(() -> new UsernameNotFoundException("No account"));
    }
}
