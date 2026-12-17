package org.dustyroom.support.books;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BookFixture extends LanguageFixture {
    @TempDir
    protected Path directory;
    protected PageSource reader;
    private Path source;
    private Supplier<Picture> detached;

    @AfterEach
    protected final void closeReader() {
        if (reader != null) {
            reader.close();
        }
    }

    protected void open(Path path) {
        source = path;
        reader = PageSourceFactory.create(path.toFile());
    }

    protected void openBook(String example) throws IOException {
        open(prepare(example));
    }

    protected void openVolume(String name) throws IOException {
        open(prepare("archives").resolveSibling(name));
    }

    protected void expectCompatibleVolumes(String first, String second) {
        List<String> volumes = FileUtils.getSortedFiles(directory.toFile(), reader.volumeFilter())
                .stream()
                .map(File::getName)
                .toList();
        assertEquals(List.of(first, second), volumes);
    }

    protected void expectForeignPageRejected(String volume) {
        try (PageSource other = PageSourceFactory.create(directory.resolve(volume).toFile())) {
            PageRef foreign = other.pages().getFirst();
            assertThrows(PageSourceException.class, () -> reader.shape(foreign));
            assertThrows(PageSourceException.class, () -> reader.load(foreign));
            assertThrows(PageSourceException.class, () -> reader.detachedLoad(foreign));
        }
    }

    protected void openRelative(String example) throws IOException {
        source = prepare(example);
        Path relative = Path.of("").toAbsolutePath().normalize().relativize(source);
        reader = PageSourceFactory.create(relative.toFile());
    }

    protected Path prepare(String name) throws IOException {
        SourceFiles files = json("/books/sources/" + name + ".json", SourceFiles.class);
        for (Map.Entry<String, String[]> entry : files.getFolders().entrySet()) {
            Path folder = Files.createDirectories(directory.resolve(entry.getKey()));
            for (String page : entry.getValue()) {
                ImageTestFixtures.writeImage(folder, page);
            }
        }
        for (Map.Entry<String, String> entry : files.getImages().entrySet()) {
            Path image = directory.resolve(entry.getKey());
            Files.createDirectories(image.getParent());
            Files.write(image, sample(entry.getValue()));
        }
        for (Map.Entry<String, Map<String, String>> entry : files.getArchives().entrySet()) {
            sampleArchive(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, String[]> entry : files.getPdfs().entrySet()) {
            ImageTestFixtures.writePdf(directory.resolve(entry.getKey()), entry.getValue());
        }
        for (String damaged : files.getDamaged()) {
            Files.write(directory.resolve(damaged), sample("broken.txt"));
        }

        return directory.resolve(files.getSource());
    }

    protected void openSample(String name) throws IOException {
        open(Files.write(directory.resolve(name), sample(name)));
    }

    protected static byte[] sample(String name) {
        return name == null ? null : bytes("/books/samples/" + name);
    }

    private void sampleArchive(String name, Map<String, String> samples) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        samples.forEach((entry, nameOfSample) -> entries.put(entry, sample(nameOfSample)));
        ImageTestFixtures.writeZip(directory.resolve(name), entries);
    }

    protected void expectRejected(String name) throws IOException {
        Path path = prepare(name);
        expectFileError(assertThrows(PageSourceException.class, () -> open(path)));
    }

    protected void expectInitialShape(int width, int height) {
        PageRef page = reader.pages().get(reader.initialPageIndex());
        assertEquals(new PageShape(width, height), reader.shape(page));
    }

    protected Picture loadInitialPage() {
        return reader.load(reader.pages().get(reader.initialPageIndex()));
    }

    protected void expectContents(String example, int initialIndex) {
        assertEquals(initialIndex, reader.initialPageIndex(), example);
        Stream<Picture> pictures = reader.pages()
                .stream()
                .map(reader::load);
        expectPages(example, pictures);
    }

    protected void expectPage(String label, Picture picture) {
        expectPages(label, Stream.of(picture));
    }

    private void expectPages(String label, Stream<Picture> pictures) {
        List<PageMetadata> expected = json("/books/metadata.json", PageSequences.class).sequence(label);
        List<PageMetadata> actual = pictures
                .map(picture -> PageMetadata.from(directory, picture))
                .toList();
        assertEquals(expected, actual, label);
    }

    protected void detachAndClose() {
        detached = reader.detachedLoad(reader.pages().getFirst());
        reader.close();
    }

    protected void expectDetachedPage(String example) {
        expectPage(example, detached.get());
    }

    protected void expectSinglePageFrom(Path chapter) {
        assertEquals(1, reader.pages().size());
        assertEquals(chapter.toString(), reader.pages().getFirst().getKey().sourceId());
    }

    protected void expectRoot(String name) {
        assertEquals(directory.resolve(name).toFile(), reader.getVolumeRoot());
    }

    protected void expectRootUnavailable() {
        assertFalse(reader.volumeFilter().test(reader.getVolumeRoot()));
    }

    protected void expectFileError(PageSourceException failure) {
        assertEquals(source.toFile(), failure.getSource());
    }

    protected void expectMissingArchive(PageSourceException failure) {
        expectFileError(failure);
        assertEquals(TestResources.text("/books/missing-zip.txt").stripTrailing(), failure.getMessage());
    }

    protected void expectClosed(PageRef page) {
        assertThrows(PageSourceException.class, () -> reader.shape(page));
        assertThrows(PageSourceException.class, () -> reader.load(page));
        assertThrows(PageSourceException.class, () -> reader.detachedLoad(page));
    }

    protected void deleteSource() throws IOException {
        deleteFile(source);
    }

    protected void deleteFile(Path path) throws IOException {
        Files.delete(path);
        assertFalse(Files.exists(path), path.toString());
    }

    protected void expectLocked() {
        assertThrows(FileSystemException.class, () -> Files.delete(source));
        assertTrue(Files.exists(source));
    }

    public static void expectCover(BufferedImage cover, String expectedImage) throws IOException {
        assertNotNull(cover);
        try (ByteArrayInputStream input = new ByteArrayInputStream(sample(expectedImage))) {
            BufferedImage expected = ImageIO.read(input);
            assertEquals(List.of(expected.getWidth(), expected.getHeight()), List.of(cover.getWidth(), cover.getHeight()));
            assertArrayEquals(pixels(expected), pixels(cover), expectedImage);
        }
    }

    protected static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
