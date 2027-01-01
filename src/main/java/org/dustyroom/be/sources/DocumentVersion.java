package org.dustyroom.be.sources;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;

/** Recheck the document path after each open against the version selected before indexing. */
final class DocumentVersion {
    private final File file;
    private final BasicFileAttributes original;

    DocumentVersion(File file) {
        this.file = file;
        original = attributes();
        if (original.isRegularFile() && original.size() == 0) {
            throw new PageSourceException(I18n.text("errors.emptyFile", file.getName()), file);
        }
    }

    void verify() {
        if (!FileUtils.sameVersion(original, attributes())) {
            throw new PageSourceException(I18n.text("ui.moved_missing_or_unavailable"), file);
        }
    }

    private BasicFileAttributes attributes() {
        try {
            // An explicitly selected symbolic link opens its target. Compare that target on every read.
            return Files.readAttributes(file.toPath(), BasicFileAttributes.class);
        } catch (IOException | SecurityException failure) {
            throw new PageSourceException(I18n.text("ui.moved_missing_or_unavailable"), file, failure);
        }
    }
}
