package org.dustyroom.be.models.book;

/** ZIP and CBZ share one archive reader and can belong to the same book. */
public enum BookFormat {
    IMAGE, PDF, ARCHIVE, UNKNOWN
}
