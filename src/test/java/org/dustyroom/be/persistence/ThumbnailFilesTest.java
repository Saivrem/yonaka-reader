package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ThumbnailFilesFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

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
    void aNewWriteCannotReplaceAnExistingFileWithTheSameId() throws IOException {
        saveTruncatedPng();
        ThumbnailFiles files = new ThumbnailFiles(database);
        byte[] replacement = anotherPng();

        assertThrowsExactly(FileAlreadyExistsException.class, () -> files.write(id, replacement));

        expectTruncatedPngUnchanged();
    }

    @Test
    void aSecondWriterKeepsTheValidVolumePreviewPublishedWhileRendering() throws IOException {
        savePng();
        ThumbnailFiles files = new ThumbnailFiles(database);

        assertFalse(files.publishVolume(id, anotherPng()));

        expectPixels(files.read(id));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void ignoresASymlinkToAValidPng() throws IOException {
        linkToPng();

        ThumbnailFiles files = new ThumbnailFiles(database);
        assertNull(files.read(id));
        assertFalse(files.canRepairVolume(id));
    }
}
