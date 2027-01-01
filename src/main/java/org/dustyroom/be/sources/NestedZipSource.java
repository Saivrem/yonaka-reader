package org.dustyroom.be.sources;

import lombok.Getter;
import org.apache.commons.lang3.function.FailableFunction;
import org.dustyroom.be.animation.gif.GifDecoder;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.io.ThumbnailRenderer;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.utils.FileUtils;

import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** One selected chapter in a ZIP/CBZ. Only images in that chapter are indexed. */
final class NestedZipSource implements PageSource {
    @Getter
    private final File volumeRoot;
    private final String sourceId;
    private final ChapterArchive chapter;
    @Getter
    private List<PageRef> pages;

    /**
     * Extracts the exact central-directory entry and indexes its images. The caller closes the source.
     * @throws PageSourceException if the chapter is missing, invalid or exceeds the extraction budget
     * @throws CancellationException if opening is cancelled
     */
    NestedZipSource(File outer, String entry, Path openingRoot, BooleanSupplier cancelled, Path directory) {
        volumeRoot = FileUtils.normalize(outer);
        sourceId = SourceAddress.key(volumeRoot.getPath(), entry);
        String title = SourceAddress.name(sourceId);
        chapter = new ChapterArchive(volumeRoot, entry, directory, openingRoot, cancelled);
        try {
            pages = index(chapter.images(cancelled), title, cancelled);
            ChapterArchive.checkCancelled(cancelled);
            if (pages.isEmpty()) {
                throw new PageSourceException(I18n.text("zip.empty", entry), volumeRoot);
            }
        } catch (RuntimeException | Error failure) {
            chapter.release();
            throw failure;
        }
    }

    private List<PageRef> index(SortedSet<String> images, String title, BooleanSupplier cancelled) {
        List<PageRef> result = new ArrayList<>(images.size());
        for (String name : images) {
            ChapterArchive.checkCancelled(cancelled);
            result.add(pageRef(name, title));
        }
        return List.copyOf(result);
    }

    private PageRef pageRef(String name, String title) {
        PageKey key = new PageKey(sourceId, name);
        return new PageRef(key, new PictureMetadata(name, title, volumeRoot.getParentFile()));
    }

    @Override
    public Predicate<File> getVolumeFilter() {
        ensureOpen();
        return ZipSource.volumeFilter(volumeRoot);
    }

    @Override
    public PageShape shape(PageRef page) {
        return read(pageName(page), () -> false, ImageDecoder::shape);
    }

    @Override
    public Picture load(PageRef page) {
        return detachedLoad(page).get();
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        return detachedLoad(page, () -> false);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, BooleanSupplier cancelled) {
        String name = pageName(page);
        return () -> {
            BufferedImage image = read(name, cancelled, ImageDecoder::read);
            return new Picture(image, page.getMetadata());
        };
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        return detachedLoad(page, cancelled);
    }

    @Override
    public BufferedImage coverFromFirstPage(BufferedImage firstPage) {
        return ThumbnailRenderer.renderCover(firstPage);
    }

    @Override
    public AnimationClip animation(PageRef page) {
        String name = pageName(page);
        return GifDecoder.read(() -> chapter.open(name, () -> false));
    }

    private <T> T read(String name, BooleanSupplier cancelled,
                       FailableFunction<ImageInputStream, T, IOException> decode) {
        try (ChapterInput input = chapter.open(name, cancelled)) {
            T result = ZipSource.decodeImage(input, input.getSize(), name, volumeRoot, decode);
            ChapterArchive.checkCancelled(cancelled);
            return result;
        } catch (IOException failure) {
            throw ZipSource.readFailure(name, volumeRoot, failure);
        }
    }

    private String pageName(PageRef page) {
        ensureOpen();
        PageKey key = page.getKey();
        if (!sourceId.equals(key.sourceId())) {
            throw new PageSourceException(I18n.text("zip.foreignPage"), volumeRoot);
        }
        return key.pageId();
    }

    private void ensureOpen() {
        if (pages.isEmpty()) {
            throw new PageSourceException(I18n.text("errors.zip_archive_is_closed"), volumeRoot);
        }
    }

    @Override
    public void close() {
        if (!pages.isEmpty()) {
            pages = List.of();
            chapter.release();
        }
    }
}
