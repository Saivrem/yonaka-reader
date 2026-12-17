package org.dustyroom.support.storage;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.ViewerView;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.Assertions;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

public final class ReadingSession implements ViewerView, AutoCloseable {
    private final AsyncViewerSession session;
    private final Consumer<String> warning;
    private ViewerFrame shown;

    ReadingSession(ReaderStore store) {
        this(store, Assertions::fail);
    }

    ReadingSession(ReaderStore store, Consumer<String> warning) {
        this.warning = warning;
        session = new AsyncViewerSession(this, PageSourceFactory::create, new DirectViewerExecutor(), Runnable::run,
                new BoundedImageCache(12, 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(), store);
    }

    void reimport(String work, List<Bookmark> expected) {
        List<List<Bookmark>> reloads = new ArrayList<>();
        session.reimportLibrary(work, () -> session.libraryTask(ReaderStore::bookmarks, reloads::add, Assertions::fail),
                Assertions::fail);
        assertEquals(List.of(expected), reloads);
    }

    public void resetAndClose() {
        List<String> rejected = new ArrayList<>();
        session.resetAndClose(() -> session.saveSettings(ReaderSettings.defaults(),
                () -> fail("Session accepted a write after reset"), rejected::add), Assertions::fail);
        assertEquals(List.of(I18n.text("ui.the_reader_is_closing")), rejected);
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
        warning.accept(message);
    }

    @Override
    public void close() {
        session.close();
    }
}
