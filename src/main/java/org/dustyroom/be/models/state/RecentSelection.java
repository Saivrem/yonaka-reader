package org.dustyroom.be.models.state;

import lombok.NonNull;
import lombok.Value;
import org.dustyroom.be.models.library.ChapterOwner;

import java.util.Map;

/** The target shown in Recent and the direct book's UUID at that time. Shelf chapters have their own IDs. */
@Value
public class RecentSelection {
    @NonNull ReadingTarget target;
    String markerId;

    public static RecentSelection from(BookState chapter, Map<ReadingTarget, ChapterOwner> owners) {
        ReadingTarget target = chapter.getTarget();
        ChapterOwner owner = owners.get(target);
        return new RecentSelection(target, owner == null ? null : owner.getMarkerId());
    }
}
