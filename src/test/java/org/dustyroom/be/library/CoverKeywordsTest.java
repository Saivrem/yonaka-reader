package org.dustyroom.be.library;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoverKeywordsTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/cover-keywords.csv")
    void keepsFirstSpellingAndOrder(String scenario, String input, String expected) {
        assertEquals(expected.replace("\r\n", "\n"), CoverKeywords.fromText(input).asText());
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/cover-matches.csv")
    void identifiesOnlyArtworkFilenames(String scenario, String words, String entry, boolean expected) {
        CoverKeywords keywords = words == null ? CoverKeywords.DEFAULTS : CoverKeywords.fromText(words);

        assertEquals(expected, keywords.matches(entry));
    }
}
