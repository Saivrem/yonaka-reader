package org.dustyroom.be.models.view;

import lombok.*;
import lombok.experimental.Accessors;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;

import java.awt.image.BufferedImage;
import java.io.File;

@Getter
@EqualsAndHashCode
@ToString
@Setter
@Accessors(chain = true)
public final class ViewerFrame {
    private PageSpread spread;
    private boolean preview;
    private long requestId;
    private String title;
    private File directory;
    private int firstPage;
    private int lastPage;
    private int pageCount;
    private boolean twoPageMode;
    private boolean shiftedPairing;
    private ReadingMode readingMode;
    private PageKey pageKey;
    private BookSelection selection;

    public boolean isRefinementOf(ViewerFrame previous) {
        return previous != null && previous.isPreview() && !preview && requestId == previous.getRequestId()
                && firstPage == previous.getFirstPage() && lastPage == previous.getLastPage()
                && readingMode == previous.getReadingMode() && pageKey.equals(previous.getPageKey());
    }

    /** Return an already rendered page in reading order, or null for a page outside this spread. */
    public BufferedImage pageImage(int pageNumber) {
        if (pageNumber == firstPage) {
            return spread.isRightToLeft() ? spread.getRight() : spread.getLeft();
        }
        if (pageNumber == lastPage) {
            return spread.isRightToLeft() ? spread.getLeft() : spread.getRight();
        }
        return null;
    }

    public BookState bookState() {
        return new BookState(selection.getTarget(), pageKey.pageId(), firstPage, pageCount, twoPageMode, readingMode)
                .setShiftedPairing(shiftedPairing);
    }

    @Builder
    public ViewerFrame(PageSpread spread, String title, File directory, int firstPage, int lastPage, int pageCount, boolean twoPageMode, ReadingMode readingMode, PageKey pageKey) {
        this.spread = spread;
        this.title = title;
        this.directory = directory;
        this.firstPage = firstPage;
        this.lastPage = lastPage;
        this.pageCount = pageCount;
        this.twoPageMode = twoPageMode;
        this.readingMode = readingMode;
        this.pageKey = pageKey;
    }

}
