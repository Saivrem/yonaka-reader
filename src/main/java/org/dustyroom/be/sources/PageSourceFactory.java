package org.dustyroom.be.sources;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

@UtilityClass
public class PageSourceFactory {
    /** Open one already selected chapter or ordinary source. The caller owns the returned source. */
    public static PageSource open(String sourceId, BooleanSupplier cancelled) {
        return openDirect(sourceId, null, cancelled);
    }

    /** Open an explicitly chosen file or folder, allowing links only up to that selection. */
    public static PageSource openDirect(String sourceId, String openingRoot, BooleanSupplier cancelled) {
        File file = new File(SourceAddress.path(sourceId));
        String entry = SourceAddress.entry(sourceId);
        if (entry == null) {
            return create(file);
        }
        Path selected = openingRoot == null ? null : Path.of(openingRoot);
        return new NestedZipSource(file, entry, selected, cancelled, Path.of(System.getProperty("java.io.tmpdir")));
    }

    /**
     * Opens one volume and indexes its pages. The caller must close the returned source.
     *
     * @throws PageSourceException if the selection is unsupported, empty or cannot be opened
     */
    public static PageSource create(File file) {
        File source = FileUtils.normalize(file);
        return switch (formatOf(source)) {
            case PDF -> new PdfSource(source);
            case ARCHIVE -> new ZipSource(source);
            case IMAGE -> new FolderSource(source);
            case UNKNOWN -> throw new PageSourceException(I18n.text("errors.unsupported_or_empty_image_source"), source);
        };
    }

    private static BookFormat formatOf(File source) {
        if (source == null) {
            return BookFormat.UNKNOWN;
        }
        if (source.isFile()) {
            return FileUtils.bookFormat(source.getName());
        }
        return source.isDirectory() ? BookFormat.IMAGE : BookFormat.UNKNOWN;
    }
}
