package org.dustyroom.be.i18n;

import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.TestResources;
import org.dustyroom.support.language.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.dustyroom.support.language.Messages.parse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class I18nTest extends LanguageFixture {
    private static Stream<String> languages() {
        return TestResources.text("/i18n/languages.txt")
                            .lines()
                            .map(filename -> filename.substring(0, filename.lastIndexOf('.')));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("languages")
    void shippedLanguagesHaveCompleteCompatibleMessages(String id) {
        I18n.select(id);
        assertEquals(id, I18n.language().getId());
        Messages.checkTranslations(I18n.english(), I18n.language());
    }

    @Test
    void partialTranslationsFallBackAndCanReorderArguments() {
        Language language = parse("partial.json");
        assertEquals("10 pages, current 3", I18n.format(language, "reading.progress", 3, 10));
        assertEquals("Open a book", I18n.format(language, "ui.open_a_book"));
        assertEquals("Continue — chapter", I18n.format(language, "recent.menuContinue", "chapter"));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvFileSource(resources = "/translations/ids.csv")
    void resolvesLegacyCodesAndNormalizesRegionalTags(String stored, String expected) {
        I18n.select(stored);
        assertEquals(expected, I18n.language().getId());
    }

    @Test
    void unknownLanguageFallsBackToEnglish() {
        I18n.select("ru-RU");
        I18n.select("missing");
        assertEquals("en-US", I18n.language().getId());
        assertEquals("Open a book", I18n.text("ui.open_a_book"));
    }

    @Test
    void invalidTranslationValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("numeric-value.json"));
    }
}
