package org.dustyroom.support.books;

import org.dustyroom.be.iterators.ImageIterator;
import org.dustyroom.be.iterators.ImageIteratorFactory;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class BookFixture extends LanguageFixture {
    @TempDir
    protected Path directory;

    @AutoClose
    protected ImageIterator reader;

    protected void open(Path source) {
        reader = ImageIteratorFactory.create(source.toFile());
    }

    protected void openRelative(Path source) {
        open(Path.of("").toAbsolutePath().normalize().relativize(source));
    }

    protected Path prepare(String name) throws IOException {
        SourceFiles files = TestResources.json("/books/sources/" + name + ".json", SourceFiles.class);
        for (Map.Entry<String, String[]> entry : files.getFolders().entrySet()) {
            folder(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Map<String, String>> entry : files.getArchives().entrySet()) {
            sampleArchive(entry.getKey(), entry.getValue());
        }
        for (String damaged : files.getDamaged()) {
            corrupt(damaged);
        }
        return directory.resolve(files.getSource());
    }

    protected Path folder(String name, String... pages) throws IOException {
        Path path = Files.createDirectories(directory.resolve(name));
        for (String page : pages) {
            ImageTestFixtures.writeImage(path, page);
        }
        return path;
    }

    protected Path archive(String name, String... pages) throws IOException {
        return ImageTestFixtures.writeZip(directory.resolve(name), pages);
    }

    protected Path sample(String name) throws IOException {
        return Files.write(directory.resolve(name), TestResources.bytes("/books/samples/" + name));
    }

    protected Path sampleArchive(String name, Map<String, String> samples) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        samples.forEach((entry, sample) -> entries.put(entry, TestResources.bytes("/books/samples/" + sample)));
        return ImageTestFixtures.writeZip(directory.resolve(name), entries);
    }

    protected Path corrupt(String name) throws IOException {
        return Files.write(directory.resolve(name), TestResources.bytes("/books/samples/broken.txt"));
    }

    protected void assertPicture(String volume, String page, Picture picture) {
        assertNotNull(picture);
        PictureMetadata metadata = picture.getMetadata();
        assertEquals(volume, metadata.getFileName(), "volume of " + page);
        assertEquals(page, metadata.getName(), "page in " + volume);
        assertNotNull(picture.getImage(), page);
    }

    protected void assertPage(String page, Picture picture) {
        assertNotNull(picture);
        assertEquals(page, picture.getMetadata().getName());
    }
}
