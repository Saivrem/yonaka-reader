package org.dustyroom.be.i18n;

import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.language.Formatting;
import org.dustyroom.support.language.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.dustyroom.support.language.Messages.parse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class I18nTest extends LanguageFixture {
    private final Formatting sample = Formatting.examples();

    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.support.language.Messages#languages")
    void shippedLanguagesHaveCompleteCompatibleMessages(String id) {
        I18n.select(id);
        Messages.checkTranslations(id);
    }

    @Test
    void partialTranslationsFallBackAndCanReorderArguments() {
        Language language = parse("partial.json");
        assertEquals(sample.getReordered(),
                I18n.format(language, "reading.progress", sample.getPage(), sample.getPages()));
        assertEquals(sample.getOpen(), I18n.format(language, "ui.open_a_book"));
    }

    @Test
    void invalidArgumentIndexFallsBackToEnglish() {
        Language language = parse("partial.json");

        assertEquals(sample.getResume(), I18n.format(language, "recent.menuContinue", sample.getChapter()));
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
        assertEquals(sample.getOpen(), I18n.text("ui.open_a_book"));
    }

    @Test
    void invalidTranslationValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("numeric-value.json"));
    }
}
