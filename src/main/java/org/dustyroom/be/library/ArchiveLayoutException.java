package org.dustyroom.be.library;

import org.dustyroom.be.i18n.I18n;

import java.util.zip.ZipException;

/** The file is a ZIP, but its entries cannot identify a single set of chapters. */
public final class ArchiveLayoutException extends ZipException {
    public ArchiveLayoutException() {
        super(I18n.text("scan.archiveLayout"));
    }
}
