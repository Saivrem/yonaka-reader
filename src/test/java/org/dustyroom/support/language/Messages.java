package org.dustyroom.support.language;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.TestResources;

import java.io.StringReader;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@UtilityClass
public class Messages {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+)\\$([sd])");

    public static Language parse(String name) {
        try (StringReader input = new StringReader(TestResources.text("/translations/" + name))) {
            return I18n.parse(input);
        }
    }

    public static void checkTranslations(Language reference, Language language) {
        Map<String, String> english = reference.getMessages();
        Map<String, String> translated = language.getMessages();
        String id = language.getId();
        if (Set.of("en-US", "ru-RU", "ja-JP").contains(id)) {
            assertEquals(english.keySet(), translated.keySet(), id);
        } else {
            assertTrue(english.keySet().containsAll(translated.keySet()), id);
        }
        translated.forEach((key, text) -> checkFormat(id, key, english.get(key), text));
    }

    private static void checkFormat(String id, String key, String pattern, String translation) {
        assertEquals(placeholders(pattern), placeholders(translation), key);
        Object[] arguments = new Object[10];
        Matcher matcher = PLACEHOLDER.matcher(pattern);
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1)) - 1;
            arguments[index] = matcher.group(2).equals("d") ? 7 : "日本語 book";
        }
        assertDoesNotThrow(() -> String.format(Locale.forLanguageTag(id), translation, arguments), key);
    }

    private static List<String> placeholders(String text) {
        return PLACEHOLDER.matcher(text)
                          .results()
                          .map(MatchResult::group)
                          .sorted()
                          .toList();
    }
}
