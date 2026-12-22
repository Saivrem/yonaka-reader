package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ThumbnailFilesFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertNull;

class ThumbnailFilesTest extends ThumbnailFilesFixture {
    @Test
    void encodesAPngWithoutUsingTheImageIoDiskCache() throws IOException {
        disconnectCacheDirectory();

        expectPng(ThumbnailFiles.encode(original));
    }

    @Test
    void decodesASmallPngWithoutUsingTheImageIoDiskCache() throws IOException {
        savePng();
        disconnectCacheDirectory();

        expectPixels(new ThumbnailFiles(database).read(id));
    }

    @Test
    void aTruncatedPngIsUnavailableAndLeftIntact() throws IOException {
        saveTruncatedPng();

        assertNull(new ThumbnailFiles(database).read(id));
        expectTruncatedPngUnchanged();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void ignoresASymlinkToAValidPng() throws IOException {
        linkToPng();

        assertNull(new ThumbnailFiles(database).read(id));
    }
}
