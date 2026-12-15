package org.dustyroom.be.utils;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.support.files.PlatformFolders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageUtilsTest extends PlatformFolders {
    @ParameterizedTest(name = "[{index}] {0} ({2})")
    @CsvFileSource(resources = "/files/paths.csv")
    void resolvesPlatformDirectoriesWithoutAccessingThem(String os, String variable,
                                                         String value, String expected) {
        Path actual = StorageUtils.directory(os, home(), environment(variable, value));

        assertEquals(root.resolve(expected), actual);
    }

    @Test
    void changingLanguageKeepsTheStorageDirectory() {
        Path original = StorageUtils.standardDirectory();
        I18n.select("ja-JP");

        assertEquals(original, StorageUtils.standardDirectory());
    }
}
