package org.dustyroom.be.models.state;

import lombok.NonNull;
import lombok.Value;

/** A chapter on the shelf, a volume under an explicitly opened folder, or a single direct source. */
@Value
public class ReadingTarget {
    @NonNull String sourceId;
    String chapterId;
    String openingRoot;

    public ReadingTarget(@NonNull String sourceId, String chapterId, String openingRoot) {
        if (chapterId != null && openingRoot != null) {
            throw new IllegalArgumentException("A library chapter cannot have a direct opening root");
        }
        this.sourceId = sourceId;
        this.chapterId = chapterId;
        this.openingRoot = openingRoot;
    }
}
