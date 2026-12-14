package org.dustyroom.be.utils;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.support.LanguageFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageUtilsTest extends LanguageFixture {
    private final Path root = Path.of("build", "path-fixtures").toAbsolutePath();
    private final String home = root.resolve("home").toString();

    @ParameterizedTest(name = "{0} on {1} ({3})")
    @CsvFileSource(resources = "/files/paths.csv")
    void resolvesPlatformDirectoriesWithoutAccessingThem(String language, String os, String variable,
                                                         String value, String expected) {
        I18n.select(language);
        assertEquals(root.resolve(expected), StorageUtils.directory(os, home, environment(variable, value)));
    }

    private Map<String, String> environment(String variable, String value) {
        if (variable == null) {
            return Map.of();
        }
        String path = value.equals("relative") ? value : root.resolve(value).toString();
        return Map.of(variable, path);
    }
}
