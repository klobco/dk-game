package dk.game.account;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Checks the logged-in account on every request against the database, so a ban or a lost admin role takes effect
 * at once, not at the next login. Admin endpoints ({@code /api/admin/**}) need the ADMIN role.
 */
public class AccountStatusFilter extends OncePerRequestFilter {

    private final AccountRepository accounts;
    private final Clock clock;

    public AccountStatusFilter(AccountRepository accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean adminPath = request.getRequestURI().startsWith("/api/admin/") || request.getRequestURI().equals("/api/admin");
        if (auth != null && auth.getPrincipal() instanceof AccountPrincipal principal) {
            Optional<Account> account = accounts.findById(principal.accountId());
            if (account.isEmpty() || account.get().isBanned(clock.instant())) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                write(response, HttpStatus.UNAUTHORIZED, "account_banned");
                return;
            }
            if (adminPath && !account.get().isAdmin()) {
                write(response, HttpStatus.FORBIDDEN, "forbidden");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void write(HttpServletResponse response, HttpStatus status, String code) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":\"" + code + "\",\"fields\":[]}");
    }
}
