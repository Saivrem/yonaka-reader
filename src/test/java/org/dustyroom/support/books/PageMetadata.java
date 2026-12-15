package org.dustyroom.support.books;

import lombok.Value;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@Value
public class PageMetadata {
    String volume;
    String page;
    String directory;

    static PageMetadata from(Path root, Picture picture) {
        assertNotNull(picture);
        PictureMetadata metadata = picture.getMetadata();
        assertNotNull(picture.getImage(), metadata.getName());
        Path relative = root.relativize(metadata.getDir().toPath());
        return new PageMetadata(metadata.getFileName(), metadata.getName(), relative.toString());
    }
}
