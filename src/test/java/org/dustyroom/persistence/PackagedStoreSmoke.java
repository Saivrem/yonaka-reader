package org.dustyroom.persistence;

import com.google.gson.reflect.TypeToken;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.JsonSerde;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.sources.PackagedPdfiumSmoke;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Runs with only the packaged application on the classpath, including on its bundled runtime.
 */
public final class PackagedStoreSmoke {
    private static final Path RESOURCES = Path.of("src/test/resources");

    private List<String> formats;
    private String scan;
    private int width;
    private int height;
    private int[][] pixels;
    private Map<String, String> openBook;
    private String settings;

    static void main(String[] args) throws IOException {
        PackagedStoreSmoke sample = fixture("storage/packaged-smoke.json", PackagedStoreSmoke.class);
        sample.checkDecoders();
        PackagedPdfiumSmoke pdf = fixture("books/pdf.json", PackagedPdfiumSmoke.class);
        pdf.verify(RESOURCES.resolve("books/samples"));
        sample.checkTranslations();
        sample.checkDatabase();
        System.out.println("Packaged SQLite and language catalogs passed");
    }

    private static <T> T fixture(String path, Class<T> type) throws IOException {
        try (Reader input = Files.newBufferedReader(RESOURCES.resolve(path))) {
            return JsonSerde.read(input, TypeToken.get(type));
        }
    }

    private void checkDecoders() throws IOException {
        for (String format : formats) {
            if (!ImageIO.getImageReadersByFormatName(format).hasNext()) {
                throw new AssertionError("Packaged PDF image decoder missing: " + format);
            }
        }

        BufferedImage image = ImageIO.read(RESOURCES.resolve(scan).toFile());
        if (image == null || image.getWidth() != width || image.getHeight() != height) {
            throw new AssertionError("Expected %s to decode to %d x %d".formatted(scan, width, height));
        }
        for (int[] sample : pixels) {
            int actual = image.getRGB(sample[0], sample[1]);
            if (sample[2] != actual) {
                throw new AssertionError("%s pixel (%d, %d) expected %08x, got %08x"
                        .formatted(scan, sample[0], sample[1], sample[2], actual));
            }
        }
    }

    private void checkTranslations() {
        String previous = I18n.language().getId();
        Map<String, String> actual = new LinkedHashMap<>();
        try {
            for (String id : openBook.keySet()) {
                I18n.select(id);
                actual.put(I18n.language().getId(), I18n.text("ui.open_a_book"));
            }
        } finally {
            I18n.select(previous);
        }
        if (!openBook.equals(actual)) {
            throw new AssertionError("Expected packaged translations %s, got %s".formatted(openBook, actual));
        }
    }

    private void checkDatabase() throws IOException {
        Path directory = Files.createTempDirectory(Path.of("build"), "packaged-smoke-");
        try {
            Path database = ProfileManager.resolve(directory, null);
            try (ReaderStore store = new SqliteReaderStore(database)) {
                store.saveSettings(fixture(settings, ReaderSettings.class));
            }
            try (ReaderStore store = new SqliteReaderStore(database)) {
                ReaderSettings expected = fixture(settings, ReaderSettings.class);
                ReaderSettings actual = store.settings();
                if (!expected.equals(actual)) {
                    throw new AssertionError("Expected packaged SQLite settings %s, got %s".formatted(expected, actual));
                }
            }
        } finally {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
                for (Path path : files) {
                    Files.delete(path);
                }
            }
            Files.delete(directory);
        }
    }
}
