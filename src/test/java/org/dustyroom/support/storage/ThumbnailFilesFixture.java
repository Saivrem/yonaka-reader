package org.dustyroom.support.storage;

import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@Isolated
public abstract class ThumbnailFilesFixture {
    private static final String SAMPLE = "/books/samples/cover.png";
    private final boolean useCache = ImageIO.getUseCache();
    private final File cacheDirectory = ImageIO.getCacheDirectory();
    private final byte[] png = TestResources.bytes(SAMPLE);
    protected final byte[] replacement = TestResources.bytes("/books/samples/blue.png");
    protected final BufferedImage original = TestResources.image(SAMPLE);
    private final int[] expected = pixels(original);
    protected final String id = UUID.randomUUID().toString();
    protected Path database;
    private Path thumbnail;
    private File disconnected;
    private byte[] truncated;

    @BeforeEach
    final void prepareFolder(@TempDir Path directory) throws IOException {
        database = directory.resolve(ProfileManager.DATABASE_NAME);
        thumbnail = Files.createDirectory(ThumbnailFiles.directory(database)).resolve(id + ".png");
    }

    protected final void disconnectCacheDirectory() throws IOException {
        Path cache = Files.createDirectory(database.resolveSibling("image-cache"));
        ImageIO.setCacheDirectory(cache.toFile());
        ImageIO.setUseCache(true);
        Files.delete(cache);
        disconnected = cache.toFile();
    }

    @AfterEach
    final void restoreImageCache() {
        try {
            assertEquals(disconnected != null || useCache, ImageIO.getUseCache());
            assertEquals(disconnected == null ? cacheDirectory : disconnected, ImageIO.getCacheDirectory());
        } finally {
            ImageIO.setUseCache(useCache);
            ImageIO.setCacheDirectory(cacheDirectory);
        }
    }

    protected final void expectPng(byte[] encoded) throws IOException {
        assertArrayEquals(Arrays.copyOf(png, 8), Arrays.copyOf(encoded, 8), "PNG signature");
        expectPixels(ImageIO.read(Files.write(thumbnail, encoded).toFile()));
    }

    protected final void expectPixels(BufferedImage actual) {
        assertNotNull(actual);
        assertEquals(original.getWidth(), actual.getWidth());
        assertEquals(original.getHeight(), actual.getHeight());
        assertArrayEquals(expected, pixels(actual));
    }

    protected final void savePng() throws IOException {
        Files.write(thumbnail, png);
    }

    protected final void saveTruncatedPng() throws IOException {
        truncated = Arrays.copyOf(png, png.length / 2);
        Files.write(thumbnail, truncated);
    }

    protected final void expectTruncatedPngUnchanged() throws IOException {
        assertArrayEquals(truncated, Files.readAllBytes(thumbnail));
    }

    protected final void linkToPng() throws IOException {
        Path real = Files.write(database.resolveSibling("original.png"), png);
        Files.createSymbolicLink(thumbnail, real);
    }
}
