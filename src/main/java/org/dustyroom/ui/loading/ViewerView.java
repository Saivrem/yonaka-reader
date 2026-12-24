package org.dustyroom.ui.loading;

import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.models.view.ViewerFrame;

import java.util.List;

public interface ViewerView {
    default void showPages(List<PageRef> pages) {
    }

    default void showBookmarks(List<Bookmark> entries) {
    }

    default void showRecentBooks(List<RecentBook> books) {
    }

    default void showAnimations(PageKey page, List<AnimatedPage> animations) {
    }

    default void useDefaultScale(FitMode mode) {
    }

    default void showBoundaryHint(String message) {
    }

    void showLoading();

    /** Suspend interaction with the old book until its replacement is displayed or rejected. */
    default void showOpening() {
        showLoading();
    }

    /** Display provisional pages without replacing the last successfully opened book. */
    default void showPreview(ViewerFrame frame, List<PageRef> pages) {
        showFrame(frame);
    }

    void showFrame(ViewerFrame frame);

    void showError(String message);

    default void showPersistenceWarning(String message) {
    }
}
