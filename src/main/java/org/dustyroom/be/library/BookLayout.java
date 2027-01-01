package org.dustyroom.be.library;

/** Select the reading level after discovery. Artwork names never decide where the pages are. */
public enum BookLayout {
    EMPTY, PAGES, VOLUMES;

    /** A document, chapter archive or populated child folder takes precedence over loose images. */
    public static BookLayout of(boolean hasImages, boolean hasVolumes) {
        if (hasVolumes) {
            return VOLUMES;
        }
        return hasImages ? PAGES : EMPTY;
    }
}
