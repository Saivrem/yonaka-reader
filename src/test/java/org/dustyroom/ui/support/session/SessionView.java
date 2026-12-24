package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.ui.loading.ViewerView;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

public final class SessionView implements ViewerView {
    final BlockingQueue<ViewerFrame> delivered = new LinkedBlockingQueue<>();
    final List<ViewerFrame> frames = new CopyOnWriteArrayList<>();
    final BlockingQueue<String> failures = new LinkedBlockingQueue<>();
    final List<String> errors = new CopyOnWriteArrayList<>();
    final List<String> hints = new CopyOnWriteArrayList<>();
    final List<String> warnings = new CopyOnWriteArrayList<>();
    final List<List<AnimatedPage>> animations = new CopyOnWriteArrayList<>();
    final List<List<RecentBook>> recent = new CopyOnWriteArrayList<>();
    final List<List<Bookmark>> bookmarks = new CopyOnWriteArrayList<>();
    volatile List<PageRef> previewPages = List.of();
    volatile List<PageRef> confirmedPages = List.of();
    final AtomicInteger loading = new AtomicInteger();
    final AtomicInteger openings = new AtomicInteger();

    @Override
    public void showOpening() {
        openings.incrementAndGet();
        showLoading();
    }

    @Override
    public void showLoading() {
        loading.incrementAndGet();
    }

    @Override
    public void showPreview(ViewerFrame frame, List<PageRef> pages) {
        previewPages = pages;
        showFrame(frame);
    }

    @Override
    public void showPages(List<PageRef> pages) {
        confirmedPages = pages;
    }

    @Override
    public void showFrame(ViewerFrame frame) {
        frames.add(frame);
        delivered.add(frame);
    }

    @Override
    public void showBoundaryHint(String message) {
        hints.add(message);
    }

    @Override
    public void showAnimations(PageKey page, List<AnimatedPage> pages) {
        animations.add(pages);
    }

    @Override
    public void showError(String message) {
        errors.add(message);
        failures.add(message);
    }

    @Override
    public void showPersistenceWarning(String message) {
        warnings.add(message);
    }

    @Override
    public void showBookmarks(List<Bookmark> entries) {
        bookmarks.add(entries);
    }

    @Override
    public void showRecentBooks(List<RecentBook> books) {
        recent.add(books);
    }

    public List<RecentBook> getRecentBooks() {
        return recent.isEmpty() ? List.of() : recent.getLast();
    }
}
