package org.dustyroom.ui.loading;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.ui.rendering.ThumbnailRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@UtilityClass
public class BookCoverLoader {
    public static BufferedImage load(String path, byte[] cover) {
        if (cover != null) {
            try (ByteArrayInputStream bytes = new ByteArrayInputStream(cover)) {
                BufferedImage image = ImageIO.read(bytes);
                if (image != null) {
                    return image;
                }
            } catch (IOException ignored) {
                // Fall back to the original page if a stored preview is damaged.
            }
        }

        if (path == null) {
            return null;
        }
        try (PageSource source = PageSourceFactory.create(Path.of(path).toFile())) {
            List<PageRef> pages = source.pages();
            if (pages.isEmpty()) {
                return null;
            }
            return ThumbnailRenderer.renderCover(source.load(pages.getFirst(),
                    ThumbnailRenderer.COVER_WIDTH, ThumbnailRenderer.COVER_HEIGHT).getImage());
        } catch (RuntimeException ignored) {
            // Missing and unreadable sources still have a card with a placeholder.
            return null;
        }
    }
}
