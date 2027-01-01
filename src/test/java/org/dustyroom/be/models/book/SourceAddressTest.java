package org.dustyroom.be.models.book;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class SourceAddressTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/nested/addresses.csv")
    void retainsTheExactPhysicalPathAndZipEntry(String scenario, String path, String entry, String expected) {
        String key = SourceAddress.key(path, entry);

        assertEquals(expected, key);
        assertEquals(path, SourceAddress.path(key));
        assertEquals(entry, SourceAddress.entry(key));
    }

    @ParameterizedTest
    @ValueSource(strings = {"zip:", "zip:0:xyz", "zip:3:abc", "zip:2147483647:x"})
    void rejectsTruncatedKeysBeforeMakingAFile(String key) {
        assertThrowsExactly(IllegalArgumentException.class, () -> SourceAddress.path(key));
    }
}
