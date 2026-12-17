package org.dustyroom.ui.library;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.ui.loading.BookCoverLoader;
import org.dustyroom.ui.rendering.ThumbnailRenderer;

import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/** A preview and its optional stored PNG. A first-page preview always follows the source. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class LibraryCover {
    private final byte[] data;
    private final BufferedImage image;

    static LibraryCover load(LibraryStore store, LibraryWork work) {
        byte[] data = work.isCustomCover() ? store.libraryCover(work.getId()) : null;
        return preview(work, data);
    }

    static LibraryCover preview(LibraryWork work, byte[] data) {
        LibrarySource first = work.getChapters().getFirst().getSource();
        String path = LibraryInspector.isAvailable(first) ? first.getPath() : null;
        return new LibraryCover(data, BookCoverLoader.load(path, data));
    }

    static LibraryCover fromFile(File file) {
        if (!FileUtils.isImage.test(file)) {
            throw new IllegalArgumentException(I18n.text("library.invalidCover"));
        }

        try (FileImageInputStream input = new FileImageInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            BufferedImage source = ImageDecoder.read(input);
            if (source == null) {
                throw new IOException("No image data");
            }
            BufferedImage preview = ThumbnailRenderer.renderCover(source);
            if (!ImageIO.write(preview, "png", output)) {
                throw new IOException("No PNG writer");
            }
            return new LibraryCover(output.toByteArray(), preview);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException(I18n.text("library.invalidCover"), failure);
        }
    }
}
