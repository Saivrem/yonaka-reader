package org.dustyroom.be.sources;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.function.FailableFunction;
import org.dustyroom.be.animation.gif.GifDecoder;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.io.ZipEntryInputStream;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.utils.FileUtils;

import javax.imageio.stream.ImageInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Slf4j
final class ZipSource implements PageSource {
    @Getter
    private final File volumeRoot;
    private final DocumentVersion version;
    @Getter
    private List<PageRef> pages;
    private ZipFile archive;

    ZipSource(File file) {
        volumeRoot = file;
        version = new DocumentVersion(file);
        try {
            archive = new ZipFile(file);
        } catch (IOException e) {
            throw new PageSourceException(I18n.text("zip.open", file.getName()), file, e);
        }

        try (Stream<? extends ZipEntry> entries = FileUtils.sortedImages(archive)) {
            version.verify();
            pages = entries
                    .map(this::pageRef)
                    .toList();
            if (pages.isEmpty()) {
                throw new PageSourceException(I18n.text("zip.empty", file.getName()), file);
            }
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private PageRef pageRef(ZipEntry entry) {
        return new PageRef(new PageKey(volumeRoot.getPath(), entry.getName()),
                new PictureMetadata(entry.getName(), volumeRoot.getName(), volumeRoot.getParentFile()));
    }

    @Override
    public Predicate<File> getVolumeFilter() {
        ensureOpen();
        return volumeFilter(volumeRoot);
    }

    static Predicate<File> volumeFilter(File volumeRoot) {
        if (!FileUtils.isZipFile.test(volumeRoot)) {
            throw new PageSourceException(I18n.text("errors.current_zip_source_is_no_longer_available"), volumeRoot);
        }
        return FileUtils.isZipFile;
    }

    @Override
    public AnimationClip animation(PageRef page) {
        validatePage(page);

        // Playback owns an independent archive handle, including after switching volumes.
        File source = volumeRoot;
        DocumentVersion expected = version;
        String entryName = page.getKey().pageId();
        return GifDecoder.read(() -> {
            ZipFile zip = new ZipFile(source);
            try {
                expected.verify();
                ZipEntry entry = zip.getEntry(entryName);
                if (entry == null) {
                    throw new IOException(I18n.text("zip.gifMissing", entryName));
                }
                return new ZipEntryInputStream(zip.getInputStream(entry), zip);
            } catch (IOException | RuntimeException | Error error) {
                try {
                    zip.close();
                } catch (IOException suppressed) {
                    error.addSuppressed(suppressed);
                }
                throw error;
            }
        });
    }

    @Override
    public PageShape shape(PageRef page) {
        validatePage(page);
        return readImage(archive, volumeRoot, page, ImageDecoder::shape);
    }

    @Override
    public Picture load(PageRef page) {
        validatePage(page);
        return new Picture(readImage(archive, volumeRoot, page, ImageDecoder::read), page.getMetadata());
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        validatePage(page);
        File source = volumeRoot;
        DocumentVersion expected = version;
        return () -> {
            try (ZipFile zip = new ZipFile(source)) {
                expected.verify();
                return new Picture(readImage(zip, source, page, ImageDecoder::read), page.getMetadata());
            } catch (IOException e) {
                throw new PageSourceException(I18n.text("zip.open", source.getName()), source, e);
            }
        };
    }

    private void validatePage(PageRef page) {
        ensureOpen();
        String currentSourceId = volumeRoot.getPath();
        if (!page.getKey().sourceId().equals(currentSourceId)) {
            throw new PageSourceException(I18n.text("zip.foreignPage"), volumeRoot);
        }
    }

    private static <T> T readImage(ZipFile zipFile, File zipFilePath, PageRef page,
                                   FailableFunction<ImageInputStream, T, IOException> decode) {
        ZipEntry entry = zipFile.getEntry(page.getKey().pageId());
        if (entry == null || entry.isDirectory()) {
            throw new PageSourceException(I18n.text("zip.missing", page.getKey().pageId()), zipFilePath);
        }
        log.debug("File: {}", entry.getName());
        try (InputStream input = zipFile.getInputStream(entry)) {
            return decodeImage(input, entry.getSize(), entry.getName(), zipFilePath, decode);
        } catch (IOException e) {
            throw readFailure(entry.getName(), zipFilePath, e);
        }
    }

    static <T> T decodeImage(InputStream input, long size, String name, File zipFilePath,
                             FailableFunction<ImageInputStream, T, IOException> decode) throws IOException {
        try (ImageInputStream imageInput = ImageDecoder.openStream(input, size)) {
            T read = decode.apply(imageInput);
            if (read == null) {
                throw new PageSourceException(I18n.text("zip.corrupt", name), zipFilePath);
            }
            return read;
        }
    }

    static PageSourceException readFailure(String name, File zipFilePath, IOException error) {
        log.warn("Can't read image {} from {}", name, zipFilePath, error);
        return new PageSourceException(I18n.text("zip.read", name, zipFilePath.getName()), zipFilePath, error);
    }

    private void ensureOpen() {
        if (archive == null) {
            throw new PageSourceException(I18n.text("errors.zip_archive_is_closed"), volumeRoot);
        }
    }

    @Override
    public void close() {
        if (archive == null) {
            return;
        }
        try {
            archive.close();
        } catch (IOException e) {
            log.warn("Can't close the ZIP file {}", volumeRoot, e);
        } finally {
            archive = null;
            pages = List.of();
        }
    }
}
