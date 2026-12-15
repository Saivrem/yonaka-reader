package org.dustyroom.support.storage;

import org.dustyroom.be.iterators.ImageIteratorFactory;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.ViewerView;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

public final class ReadingSession implements ViewerView, AutoCloseable {
    private final AsyncViewerSession session;
    private ViewerFrame shown;

    ReadingSession(ReaderStore store) {
        session = new AsyncViewerSession(this, ImageIteratorFactory::create, new DirectViewerExecutor(), Runnable::run,
                new BoundedImageCache(12, 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(), store);
    }

    public void open(Path source) {
        shown = null;
        session.open(source.toFile());
        assertNotNull(shown, source.toString());
    }

    public void configureDefaults(ReaderSettings settings) {
        session.configureDefaults(settings);
    }

    public void selectShiftedSpread(int page) {
        session.goToPage(page);
        session.toggleTwoPageMode();
        session.setComicsReadingMode();
        shiftPairing();
    }

    public void shiftPairing() {
        session.shiftPairing();
    }

    public void remember() {
        session.remember(shown);
    }

    public void assertSpread(SpreadSnapshot expected, String step) {
        assertNotNull(shown, step);
        assertEquals(expected, SpreadSnapshot.from(shown), step);
    }

    @Override
    public void showLoading() {
        shown = null;
    }

    @Override
    public void showFrame(ViewerFrame frame) {
        shown = frame;
    }

    @Override
    public void showError(String message) {
        fail(message);
    }

    @Override
    public void showPersistenceWarning(String message) {
        fail(message);
    }

    @Override
    public void close() {
        session.close();
    }
}
