package org.dustyroom.be.models.book;

import org.dustyroom.be.utils.FileUtils;

import static org.dustyroom.be.utils.Constants.CBZ_EXTENSION;
import static org.dustyroom.be.utils.Constants.IMAGE_FORMATS;
import static org.dustyroom.be.utils.Constants.PDF_EXTENSION;
import static org.dustyroom.be.utils.Constants.ZIP_EXTENSION;

/** ZIP and CBZ use the same decoder but form separate sequences of volumes. */
public enum BookFormat {
    IMAGE, PDF, ZIP, CBZ, UNKNOWN;

    /** Classifies a stored source without accessing the disk. A directory represents loose images. */
    public static BookFormat fromSource(String path, boolean directory) {
        if (directory) {
            return IMAGE;
        }
        String extension = FileUtils.allowedExtension(path).orElse("");
        return switch (extension) {
            case PDF_EXTENSION -> PDF;
            case ZIP_EXTENSION -> ZIP;
            case CBZ_EXTENSION -> CBZ;
            default -> IMAGE_FORMATS.contains(extension) ? IMAGE : UNKNOWN;
        };
    }
}
