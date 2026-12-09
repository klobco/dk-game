package dk.game.account;

import java.util.List;

/** Languages the game ships in. Add a code here and a translation file in the client to add a language. */
public final class SupportedLocales {

    public static final List<String> ALL = List.of("en", "sk", "cs");
    public static final String PATTERN = "en|sk|cs";

    private SupportedLocales() {
    }
}
