package org.dustyroom.be.models.book;

/** ZIP and CBZ share one archive reader and can belong to the same book. */
public enum BookFormat {
    IMAGE, PDF, ARCHIVE, UNKNOWN;

    /** A standalone document can form a volume without a folder of loose pages. */
    public boolean isDocument() {
        return this == ARCHIVE || this == PDF;
    }
}
