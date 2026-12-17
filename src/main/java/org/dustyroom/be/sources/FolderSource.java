package org.dustyroom.be.sources;

import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.function.FailableFunction;
import org.dustyroom.be.animation.gif.GifDecoder;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.utils.FileUtils;

import javax.imageio.stream.FileImageInputStream;
import javax.imageio.stream.ImageInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

@Slf4j
final class FolderSource implements PageSource {
    @Getter
    private final File volumeRoot;
    @Getter
    @Accessors(fluent = true)
    private final List<PageRef> pages;
    @Getter
    @Accessors(fluent = true)
    private final int initialPageIndex;

    FolderSource(File source) {
        boolean selectedImage = source.isFile();
        volumeRoot = selectedImage ? source.getParentFile() : source;
        List<File> images = FileUtils.getSortedFiles(volumeRoot, FileUtils.isImage);
        if (images.isEmpty()) {
            throw new PageSourceException(I18n.text("errors.no_supported_images_found"), source);
        }

        initialPageIndex = selectedImage ? FileUtils.indexOfFile(images, source) : 0;
        if (initialPageIndex < 0) {
            throw new PageSourceException(I18n.text("errors.current_volume_no_longer_exists"), source);
        }
        pages = images
                .stream()
                .map(this::pageRef)
                .toList();
    }

    private PageRef pageRef(File image) {
        return new PageRef(new PageKey(volumeRoot.getPath(), image.getPath()),
                new PictureMetadata(image.getName(), volumeRoot.getName(), volumeRoot));
    }

    @Override
    public Predicate<File> volumeFilter() {
        return FileUtils.containsImages;
    }

    @Override
    public AnimationClip animation(PageRef page) {
        if (!page.getKey().sourceId().equals(volumeRoot.getPath())) {
            throw new IllegalArgumentException(I18n.text("errors.wrong_source"));
        }
        Path path = Path.of(page.getKey().pageId());
        return GifDecoder.read(() -> Files.newInputStream(path));
    }

    @Override
    public PageShape shape(PageRef page) {
        return readImage(imageFile(page), ImageDecoder::shape);
    }

    @Override
    public Picture load(PageRef page) {
        return detachedLoad(page).get();
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        File file = imageFile(page);
        return () -> new Picture(readImage(file, ImageDecoder::read), page.getMetadata());
    }

    private File imageFile(PageRef page) {
        File imageFile = new File(page.getKey().pageId());
        if (!page.getKey().sourceId().equals(volumeRoot.getPath())) {
            throw new PageSourceException(I18n.text("image.foreignPage"), imageFile);
        }
        return imageFile;
    }

    private static <T> T readImage(File imageFile, FailableFunction<ImageInputStream, T, IOException> decode) {
        try (FileImageInputStream input = new FileImageInputStream(imageFile)) {
            T read = decode.apply(input);
            if (read == null) {
                throw new PageSourceException(I18n.text("image.corrupt", imageFile.getName()), imageFile);
            }
            return read;
        } catch (IOException e) {
            log.warn("Can't read the file {}", imageFile, e);
            throw new PageSourceException(I18n.text("image.read", imageFile.getName()), imageFile, e);
        }
    }
}
