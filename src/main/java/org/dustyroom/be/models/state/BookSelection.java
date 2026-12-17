package org.dustyroom.be.models.state;

import lombok.NonNull;
import lombok.Value;
import org.dustyroom.be.models.library.ChapterOwner;

import java.util.Map;

/** A reading context bound to the direct book observed when it was selected. Shelf chapters have stable IDs. */
@Value
public class BookSelection {
    @NonNull ReadingTarget target;
    String markerId;

    public static BookSelection from(BookState chapter, Map<ReadingTarget, ChapterOwner> owners) {
        ReadingTarget target = chapter.getTarget();
        ChapterOwner owner = owners.get(target);
        return new BookSelection(target, owner == null ? null : owner.getMarkerId());
    }
}
