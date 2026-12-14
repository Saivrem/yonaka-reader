package org.dustyroom.support.storage;

import lombok.Value;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.view.ViewerFrame;

@Value
public class SpreadSnapshot {
    int firstPage;
    int lastPage;
    boolean twoPageMode;
    boolean shiftedPairing;
    ReadingMode readingMode;

    public static SpreadSnapshot from(ViewerFrame frame) {
        return new SpreadSnapshot(frame.getFirstPage(), frame.getLastPage(), frame.isTwoPageMode(),
                frame.isShiftedPairing(), frame.getReadingMode());
    }
}
