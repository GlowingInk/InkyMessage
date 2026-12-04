package ink.glowing.text.replace;

import ink.glowing.text.replace.Replacer.FoundSpot;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.event.ClickEvent.openUrl;

/**
 * Replacers provided by InkyMessage.
 */
public final class StandardReplacers {
    private StandardReplacers() { }

    /**
     * Character allowed by {@link java.net.URI} in path, query and fragment, other than {@code #}.
     */
    private static final String URI_CHAR = "(?:[\\w\\-.~!*'();/?:@&=+$,[^\\x00-\\x7F\\p{Z}\\p{Cc}]]|%\\p{XDigit}{2})";

    /**
     * Pattern matching HTTP(S) URLs.
     */
    public static final Pattern URL_PATTERN = Pattern.compile( // TODO Use MC's one?
            "[hH][tT][tT][pP][sS]?://" +                                                    // https://
            "((?:(?:[\\w\\-]+\\.)+[\\w\\-]+|localhost)(?::\\d{1,5})?)" +                    // domain.com:80
            "((?:[/?]" + URI_CHAR + "*?(?:#" + URI_CHAR + "+?)?|#" + URI_CHAR + "+?)" +     // /path?query#fragment
            "(?=[()\\[\\].,!?]?(?!" + URI_CHAR + ")))?",
            Pattern.UNICODE_CASE
    );

    private static final Replacer URL = input -> {
        if (!input.contains("://")) return List.of();
        Matcher matcher = URL_PATTERN.matcher(input);
        List<FoundSpot> spots = new ArrayList<>(0);
        for (int count = 0; matcher.find(); count++) {
            String url = matcher.group();
            spots.add(new FoundSpot(matcher.start(), matcher.end(), count, _ -> text(url).clickEvent(openUrl(url))));
        }
        return spots;
    };

    /**
     * Replacer that makes HTTP(S) URLs clickable.
     * @return the replacer
     * @see #URL_PATTERN
     */
    public static @NotNull Replacer urlReplacer() {
        return URL;
    }
}
