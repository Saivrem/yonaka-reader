package org.dustyroom.be.iterators;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.BookFormat;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;

@UtilityClass
public class ImageIteratorFactory {

    public static ImageIterator create(File source) {
        return switch (formatOf(source)) {
            case PDF -> new PdfIterator(source);
            case ARCHIVE -> new ZipIterator(source);
            case IMAGE -> new FileImageIterator(source);
            case UNKNOWN -> throw new ImageIteratorException(I18n.text("errors.unsupported_or_empty_image_source"), source);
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
