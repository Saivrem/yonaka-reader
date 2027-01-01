package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.be.io.ThumbnailRenderer;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.FileUtils;

import javax.imageio.stream.FileImageInputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Selects and scales one cover on the worker without changing the order of pages. */
@UtilityClass
public class CoverImage {
    private static final CoverKeywords FIRST_PAGE = new CoverKeywords(List.of());

    public static BufferedImage discover(LibraryWork work, CoverKeywords keywords) {
        if (!BookIdentity.readable(work)) {
            return null;
        }
        LibrarySource first = work.getChapters().getFirst().getSource();
        Path path = LibraryInspector.availablePath(first);
        if (path != null && SourceAddress.entry(first.getPath()) != null) {
            BufferedImage cover = fromVolume(path.toFile(), keywords, null, true);
            return cover == null ? chapterCover(first.getPath(), null) : cover;
        }
        return path == null ? null : discover(work.getRoot(), path, first.isDirectory(), keywords, null);
    }

    /** A new preview may only represent the contents verified for this volume. */
    public static BufferedImage forVolume(LibrarySource volume, CoverKeywords keywords) {
        return forVolume(volume, keywords, null);
    }

    public static BufferedImage forVolume(LibrarySource volume, CoverKeywords keywords,
                                          Function<File, BufferedImage> firstPage) {
        Path path = LibraryPaths.localPath(SourceAddress.path(volume.getPath())).orElse(null);
        BasicFileAttributes before = LibraryInspector.availableAttributes(path, volume);
        String expected = volume.getStamp();
        if (before == null || expected == null) {
            return null;
        }

        // Only the first render needs a digest. A replacement may retain both size and timestamp.
        String verified = LibraryStamp.of(path, expected);
        if (!LibraryStamp.sameContent(expected, verified)) {
            return null;
        }
        BufferedImage image = SourceAddress.entry(volume.getPath()) == null
                ? fromVolume(path.toFile(), keywords, firstPage, false) : chapterCover(volume.getPath(), firstPage);
        if (image == null) {
            return null;
        }

        // A different file can take the same path while a page renders.
        BasicFileAttributes after = LibraryInspector.availableAttributes(path, volume);
        if (after == null || !FileUtils.sameVersion(before, after)) {
            return null;
        }
        if (volume.isDirectory() && !verified.equals(LibraryStamp.of(path))) {
            return null;
        }
        return image;
    }

    /** Prefer artwork at the selected root, then beside the document, then inside this volume. */
    public static BufferedImage discover(String root, String sourcePath, CoverKeywords keywords) {
        return discover(root, sourcePath, keywords, null);
    }

    public static BufferedImage discover(String root, String sourcePath, CoverKeywords keywords,
                                         Function<File, BufferedImage> firstPage) {
        if (SourceAddress.entry(sourcePath) != null) {
            return chapterCover(sourcePath, firstPage);
        }
        Path source = LibraryPaths.localPath(sourcePath).orElse(null);
        if (source == null) {
            return null;
        }
        BasicFileAttributes attributes = LibraryPaths.bookAttributes(source);
        return attributes == null ? null : discover(root, source, attributes.isDirectory(), keywords, firstPage);
    }

    private static BufferedImage discover(String root, Path source, boolean directory, CoverKeywords keywords,
                                          Function<File, BufferedImage> firstPage) {
        Path folder = directory ? source : source.getParent();
        Path parent = folder.getParent();
        if (parent != null && parent.toString().equals(root)) {
            BufferedImage artwork = besideDocument(parent, keywords);
            if (artwork != null) {
                return artwork;
            }
        }
        if (!directory) {
            BufferedImage artwork = besideDocument(folder, keywords);
            if (artwork != null) {
                return artwork;
            }
        }
        return fromVolume(source.toFile(), keywords, firstPage, false);
    }

    /** The editor's explicit first-page command ignores all named artwork. */
    public static BufferedImage firstPage(LibraryWork work) {
        if (!BookIdentity.readable(work)) {
            return null;
        }
        LibrarySource first = work.getChapters().getFirst().getSource();
        File file = LibraryInspector.availableFile(first);
        if (file == null) {
            return null;
        }
        return SourceAddress.entry(first.getPath()) == null
                ? fromVolume(file, FIRST_PAGE, null, false) : chapterCover(first.getPath(), null);
    }

    /** @throws IllegalArgumentException if the chosen image is unsupported or cannot be decoded */
    public static BufferedImage fromFile(File file) {
        if (!FileUtils.isImage.test(file)) {
            throw new IllegalArgumentException(I18n.text("library.invalidCover"));
        }
        try (FileImageInputStream input = new FileImageInputStream(file)) {
            BufferedImage image = ImageDecoder.read(input);
            if (image == null) {
                throw new IOException("No image data");
            }
            return ThumbnailRenderer.renderCover(image);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException(I18n.text("library.invalidCover"), failure);
        }
    }

    private static BufferedImage besideDocument(Path folder, CoverKeywords keywords) {
        if (keywords.getValues().isEmpty()) {
            return null;
        }
        List<File> candidates = FileUtils.children(folder.toFile())
                .filter(file -> keywords.matches(file.getName()))
                .sorted(Comparator.comparing(File::getName, keywords.order()))
                .toList();
        for (File file : candidates) {
            try {
                return fromFile(file);
            } catch (IllegalArgumentException ignored) {
                // A damaged sidecar must not hide another cover or the book itself.
            }
        }
        return null;
    }

    private static BufferedImage chapterCover(String sourceId, Function<File, BufferedImage> firstPage) {
        try {
            if (firstPage != null) {
                BufferedImage cached = firstPage.apply(new File(SourceAddress.path(sourceId)));
                if (cached != null) {
                    return cached;
                }
            }
            try (PageSource chapter = PageSourceFactory.open(sourceId, () -> false)) {
                return render(chapter, chapter.getPages().getFirst());
            }
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private static BufferedImage fromVolume(File file, CoverKeywords keywords, Function<File, BufferedImage> firstPage,
                                            boolean artworkOnly) {
        if (artworkOnly && keywords.getValues().isEmpty()) {
            return null;
        }
        boolean pdf = FileUtils.isPdf.test(file);
        if (pdf && firstPage != null) {
            try {
                BufferedImage cover = firstPage.apply(file);
                if (cover != null) {
                    return cover;
                }
            } catch (PageSourceException unavailable) {
                // Never substitute a different revision when the displayed PDF changed during the read.
                return null;
            }
        }
        try (PageSource source = PageSourceFactory.create(file)) {
            // PDF pages have numeric names and cannot match an artwork filename.
            if (pdf || keywords.getValues().isEmpty()) {
                return render(source, source.getPages().getFirst());
            }

            List<PageRef> candidates = new ArrayList<>();
            PageRef first = null;
            for (PageRef page : source.getPages()) {
                if (keywords.matches(page.getMetadata().getName())) {
                    candidates.add(page);
                } else if (first == null) {
                    first = page;
                }
            }

            candidates.sort(Comparator.comparing(page -> page.getMetadata().getName(), keywords.order()));
            for (PageRef page : candidates) {
                BufferedImage image = render(source, page);
                if (image != null) {
                    return image;
                }
            }
            return artworkOnly || first == null ? null : render(source, first);
        } catch (RuntimeException ignored) {
            // The source may have disappeared since discovery.
            return null;
        }
    }

    private static BufferedImage render(PageSource source, PageRef page) {
        try {
            return ThumbnailRenderer.renderCover(source.load(page,
                    ThumbnailRenderer.COVER_WIDTH, ThumbnailRenderer.COVER_HEIGHT).getImage());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
