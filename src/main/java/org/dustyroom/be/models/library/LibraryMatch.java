package org.dustyroom.be.models.library;

/** Result of checking a whole book before accepting its first chapter in a scan. */
public enum LibraryMatch {
    IMPORT, COPY, DEFER, BROKEN
}
