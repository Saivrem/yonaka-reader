package org.dustyroom.support.books;

import org.dustyroom.be.iterators.ImageIterator;
import org.dustyroom.be.iterators.ImageIteratorException;
import org.dustyroom.be.iterators.ImageIteratorFactory;
import org.dustyroom.be.models.book.Picture;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.dustyroom.be.models.direction.Direction.NEXT;
import static org.dustyroom.be.models.direction.Direction.PREV;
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
    protected ImageIterator reader;
    private final List<Path> images = new ArrayList<>();
    private Path source;
    private Path replacement;

    @AfterEach
    protected final void closeReader() {
        if (reader != null) {
            reader.close();
        }
    }

    protected void open(Path path) {
        source = path;
        reader = ImageIteratorFactory.create(path.toFile());
    }

    protected void openBook(String example) throws IOException {
        open(prepare(example));
    }

    protected void openSibling(String example, String selected) throws IOException {
        open(prepare(example).resolveSibling(selected));
    }

    protected void expectNeighbors(String previous, String next) {
        assertEquals(volume(previous), reader.adjacentVolume(PREV));
        assertEquals(volume(next), reader.adjacentVolume(NEXT));
    }

    private File volume(String name) {
        return name == null ? null : source.resolveSibling(name).toFile();
    }

    protected void openRelative(String example) throws IOException {
        source = prepare(example);
        Path relative = Path.of("").toAbsolutePath().normalize().relativize(source);
        reader = ImageIteratorFactory.create(relative.toFile());
    }

    protected Path prepare(String name) throws IOException {
        SourceFiles files = json("/books/sources/" + name + ".json", SourceFiles.class);
        for (Map.Entry<String, String[]> entry : files.getFolders().entrySet()) {
            folder(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Map<String, String>> entry : files.getArchives().entrySet()) {
            sampleArchive(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, String[]> entry : files.getPdfs().entrySet()) {
            ImageTestFixtures.writePdf(directory.resolve(entry.getKey()), entry.getValue());
        }
        for (String damaged : files.getDamaged()) {
            Files.write(directory.resolve(damaged), bytes("/books/samples/broken.txt"));
        }

        if (files.getReplacement() != null) {
            replacement = directory.resolve(files.getReplacement());
        }
        return directory.resolve(files.getSource());
    }

    final void folder(String name, String... pages) throws IOException {
        Path path = Files.createDirectories(directory.resolve(name));
        for (String page : pages) {
            images.add(ImageTestFixtures.writeImage(path, page));
        }
    }

    final void archive(String name, String... pages) throws IOException {
        ImageTestFixtures.writeZip(directory.resolve(name), pages);
    }

    protected void openSample(String name) throws IOException {
        open(Files.write(directory.resolve(name), bytes("/books/samples/" + name)));
    }

    private void sampleArchive(String name, Map<String, String> samples) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        samples.forEach((entry, sample) -> entries.put(entry, bytes("/books/samples/" + sample)));
        ImageTestFixtures.writeZip(directory.resolve(name), entries);
    }

    protected void expectRejected(String name) throws IOException {
        Path path = prepare(name);
        expectFileError(assertThrows(ImageIteratorException.class, () -> open(path)));
    }

    protected void expectPages(String label, Picture... pictures) {
        List<PageMetadata> expected = json("/books/metadata.json", PageSequences.class).sequence(label);
        List<PageMetadata> actual = Arrays.stream(pictures)
                .map(picture -> PageMetadata.from(directory, picture))
                .toList();
        assertEquals(expected, actual, label);
    }

    protected Supplier<Picture> detachFirstPage() {
        return reader.detachedLoad(reader.pages().getFirst());
    }

    protected void selectReplacement() {
        reader.setFile(replacement.toFile());
    }

    protected void expectAllImagesPresent() {
        for (Path image : images) {
            assertTrue(Files.exists(image), image.toString());
        }
    }

    protected void expectSinglePageFrom(Path chapter) {
        assertEquals(1, reader.pages().size());
        assertEquals(chapter.toString(), reader.pages().getFirst().getKey().sourceId());
    }

    protected void expectFolderRoot() {
        expectRoot(source.getParent());
    }

    protected void expectFileRoot() {
        expectRoot(source);
    }

    private void expectRoot(Path expected) {
        assertTrue(reader.getVolumeRoot().isAbsolute());
        assertEquals(expected.toFile(), reader.getVolumeRoot());
    }

    protected void expectFileError(ImageIteratorException failure) {
        assertEquals(source.toFile(), failure.getSource());
    }

    protected void expectFolderError(ImageIteratorException failure) {
        assertEquals(source.getParent().toFile(), failure.getSource());
    }

    protected void expectMissingArchive(ImageIteratorException failure) {
        expectFileError(failure);
        assertEquals(TestResources.text("/books/missing-zip.txt").stripTrailing(), failure.getMessage());
    }

    protected void expectClosed() {
        assertThrows(ImageIteratorException.class, reader::next);
        assertThrows(ImageIteratorException.class, reader::init);
        assertThrows(ImageIteratorException.class, reader::nextVol);
        assertThrows(ImageIteratorException.class, () -> reader.setFile(source.toFile()));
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

    protected void expectCover(BufferedImage cover, String sample) throws IOException {
        assertNotNull(cover);
        try (ByteArrayInputStream input = new ByteArrayInputStream(bytes("/books/samples/" + sample))) {
            BufferedImage expected = ImageIO.read(input);
            assertEquals(List.of(expected.getWidth(), expected.getHeight()), List.of(cover.getWidth(), cover.getHeight()));
            assertArrayEquals(pixels(expected), pixels(cover), sample);
        }
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
