package org.dustyroom.be.utils;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.support.files.PlatformFolders;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageUtilsTest extends PlatformFolders {
    @ParameterizedTest(name = "{0} on {1} ({3})")
    @CsvFileSource(resources = "/files/paths.csv")
    void resolvesPlatformDirectoriesWithoutAccessingThem(String language, String os, String variable,
                                                         String value, String expected) {
        I18n.select(language);
        Path actual = StorageUtils.directory(os, home(), environment(variable, value));

        assertEquals(root.resolve(expected), actual);
    }
}
