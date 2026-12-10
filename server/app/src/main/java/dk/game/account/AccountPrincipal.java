package dk.game.account;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** The logged-in account as Spring Security sees it. */
public record AccountPrincipal(long accountId, String email, String passwordHash, boolean banned) implements UserDetails {

    static AccountPrincipal from(Account account, java.time.Instant now) {
        return new AccountPrincipal(account.getId(), account.getEmail(), account.getPasswordHash(), account.isBanned(now));
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_PLAYER"));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !banned;
    }
}
