package org.dustyroom.be.models.state;

import lombok.Data;
import lombok.NonNull;
import lombok.experimental.Accessors;
import org.dustyroom.be.models.direction.ReadingMode;

/** Cursor and presentation for one reading context. Physical identity belongs to BookSelection. */
@Data
@Accessors(chain = true)
public final class BookState {
    @NonNull private ReadingTarget target;
    private String pageId;
    private int pageNumber;
    private int pageCount;
    private boolean twoPageMode;
    private boolean shiftedPairing;
    private ReadingMode readingMode;

    public BookState(@NonNull ReadingTarget target, String pageId, int pageNumber, int pageCount,
                     boolean twoPageMode, ReadingMode readingMode) {
        this.target = target;
        this.pageId = pageId;
        this.pageNumber = pageNumber;
        this.pageCount = pageCount;
        this.twoPageMode = twoPageMode;
        this.readingMode = readingMode;
    }
}
