package dk.game.common;

import org.springframework.http.HttpStatus;

/**
 * A rule the player broke or a thing that does not exist. The {@code code} is a stable key the client
 * translates (for example {@code email_taken}), so error text is never hard-coded in one language.
 */
public class GameException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public GameException(HttpStatus status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    public static GameException notFound(String code) {
        return new GameException(HttpStatus.NOT_FOUND, code);
    }

    public static GameException conflict(String code) {
        return new GameException(HttpStatus.CONFLICT, code);
    }

    public static GameException badRequest(String code) {
        return new GameException(HttpStatus.BAD_REQUEST, code);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
