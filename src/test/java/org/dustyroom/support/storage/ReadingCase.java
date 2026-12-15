package org.dustyroom.support.storage;

import lombok.Getter;
import org.dustyroom.support.books.ImageTestFixtures;

import java.io.IOException;
import java.nio.file.Path;

import static org.dustyroom.support.TestResources.json;

public final class ReadingCase {
    private String name;
    private String format;
    private String book;
    private String[] pages;
    private int pageCount;
    @Getter
    private int target;
    private String expected;

    public Path createBook(Path directory) throws IOException {
        Path source = directory.resolve(book);
        return switch (format) {
            case "directory" -> {
                for (String page : pages) {
                    ImageTestFixtures.writeImage(source, page);
                }
                yield source;
            }
            case "zip", "cbz" -> ImageTestFixtures.writeZip(source, pages);
            case "pdf" -> ImageTestFixtures.writePdf(source, pageCount);
            default -> throw new IllegalArgumentException(format);
        };
    }

    public SpreadSnapshot expectedSpread() {
        return json("/storage/reading/" + expected + ".json", SpreadSnapshot.class);
    }

    @Override
    public String toString() {
        return name;
    }
}
