package org.dustyroom.be.sources;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;

@UtilityClass
public class PageSourceFactory {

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
