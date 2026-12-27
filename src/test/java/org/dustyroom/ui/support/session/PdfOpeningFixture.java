package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.storage.ShelfFixture;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.AfterEach;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public abstract class PdfOpeningFixture extends RecentFixture {
    private final ManualTasks tasks = new ManualTasks();
    private final SessionView view = new SessionView();
    private AsyncViewerSession session;
    private Path pdf;
    private ReadingTarget target;

    protected void openPdf(boolean shelf, boolean turned) throws IOException {
        Path folder = Files.createDirectory(directory.toRealPath().resolve("Series"));
        pdf = Files.write(folder.resolve("2.pdf"), bytes("/books/samples/opening.pdf"));
        session = new AsyncViewerSession(view, PageSourceFactory::create, tasks, Runnable::run,
                new BoundedImageCache(2, 8 * 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(), store);
        if (shelf) {
            Files.write(folder.resolve("1.pdf"), bytes("/books/samples/layered.pdf"));
            ShelfFixture.importScanned(store, new LibraryScanner().rescanWork(folder));
            session.open(ShelfFixture.shelfChapter(store, pdf.toString()).getTarget());
        } else {
            session.open(pdf.toFile());
        }
        tasks.drain();
        assertEquals(List.of(), view.errors);
        ViewerFrame frame = view.frames.getLast();
        target = frame.getSelection().getTarget();
        assertEquals(1, frame.getFirstPage());
        // A mark only in the displayed raster distinguishes reuse from a second render of the white PDF.
        BufferedImage page = frame.pageImage(1);
        Graphics2D graphics = page.createGraphics();
        try {
            graphics.setColor(Color.RED);
            graphics.fillRect(0, 0, page.getWidth(), page.getHeight());
        } finally {
            graphics.dispose();
        }
        if (turned) {
            turnBeforeSaving();
        }
    }

    protected void addExternalArtwork() throws IOException {
        Files.write(pdf.resolveSibling("cover.png"), bytes("/books/samples/cover.png"));
    }

    protected void changePdfVersion() throws IOException {
        Files.setLastModifiedTime(pdf, FileTime.fromMillis(Files.getLastModifiedTime(pdf).toMillis() - 10000));
    }

    private void turnBeforeSaving() {
        session.next();
        tasks.drain();
        assertEquals(2, view.frames.getLast().getFirstPage());
    }

    protected void saveOpening() {
        session.remember(view.frames.getLast());
        tasks.drain();
        assertEquals(List.of(), view.errors);
        assertEquals(List.of(), view.warnings);
    }

    protected void expectSolidCover(int width, int height, int color) {
        BufferedImage cover = store.recentCover(target);
        assertNotNull(cover);
        assertEquals(List.of(width, height), List.of(cover.getWidth(), cover.getHeight()));
        int[] expected = new int[width * height];
        Arrays.fill(expected, color);
        assertArrayEquals(expected, pixels(cover));
    }

    protected void expectExternalArtwork() throws IOException {
        expectCover(store.recentCover(target), "cover.png");
    }

    protected void expectNoCover() {
        assertNull(store.recentCoverId(target));
    }

    @AfterEach
    final void closeViewer() {
        if (session != null) {
            session.close();
            tasks.drain();
            store = null;
        }
    }
}
