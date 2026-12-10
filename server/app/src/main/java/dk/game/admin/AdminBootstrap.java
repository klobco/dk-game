package dk.game.admin;

import dk.game.account.Account;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Makes the accounts listed in {@code ADMIN_EMAILS} (comma separated) admins when the server starts. This is how
 * the first admin appears; further admins can be named in the portal.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final Set<String> emails;

    public AdminBootstrap(JdbcTemplate jdbc, @Value("${dk.admin-emails:}") String adminEmails) {
        this.jdbc = jdbc;
        this.emails = Arrays.stream(adminEmails.split(","))
                .map(e -> e.trim().toLowerCase(Locale.ROOT)).filter(e -> !e.isEmpty()).collect(Collectors.toSet());
    }

    @Override
    public void run(ApplicationArguments args) {
        emails.forEach(this::promote);
    }

    /** A listed email that signs up later becomes admin at once. */
    public boolean isListed(String email) {
        return emails.contains(email);
    }

    private void promote(String email) {
        jdbc.update("update accounts set role = ? where email = ?", Account.ROLE_ADMIN, email);
    }
}
