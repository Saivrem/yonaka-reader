package org.dustyroom.ui.support.files;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.books.BookFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.navigation.BookMap;
import org.dustyroom.ui.navigation.BookNavigator;
import org.dustyroom.ui.navigation.BookProbe;
import org.dustyroom.ui.navigation.SpreadPlanner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BookProbeFixture extends BookFixture {
    private final BookProbe probe = new BookProbe();
    private Path volume;
    private BookSelection direct;
    private BookSelection inFolder;
    private Path series;
    private ReadingTarget selected;

    protected final void selectRelativeImage(String file) {
        volume = Path.of(file);
        selected = probe.select(volume.toFile(), _ -> Optional.empty(), () -> false);
    }

    protected final void expectAbsoluteImagePath() {
        assertEquals(new ReadingTarget(volume.toAbsolutePath().toString(), null, null), selected);
    }

    protected final void selectVolume(String example) throws IOException {
        volume = prepare(example).toRealPath();
        ReadingTarget target = new ReadingTarget(volume.toString(), null, null);
        direct = BookIdentity.capture(target);
        inFolder = BookIdentity.capture(target.withOpeningRoot(volume.getParent().toString()));
        expectAccess(true);
    }

    protected final void redirectVolume() throws IOException {
        Path moved = Files.move(volume, Files.createTempDirectory(directory, "moved").resolve(volume.getFileName()));
        Files.createSymbolicLink(volume, moved);
    }

    protected final void expectAccess(boolean folderAvailable) {
        try (ReaderStore store = ReaderStore.disabled()) {
            assertTrue(BookProbe.isAvailable(direct, store));
            assertEquals(folderAvailable, BookProbe.isAvailable(inFolder, store));
        }
    }

    protected final void prepareSeries() throws IOException {
        series = Files.createDirectory(directory.resolve("Series"));
        byte[] chapter = Files.readAllBytes(prepare("one-entry"));
        Files.write(series.resolve("01.zip"), chapter);
        ImageTestFixtures.writeZip(series.resolve("02.cbz"), Map.of(
                "Book/10.zip", chapter, "Book/5.5.cbz", chapter, "Book/5.zip", chapter,
                "Book/cover.png", sample("blue.png")));
        Files.write(series.resolve("03.CBZ"), chapter);
    }

    protected final void addBrokenNeighbor() throws IOException {
        Files.write(series.resolve("04.zip"), sample("broken.txt"));
    }

    protected final void selectNestedVolume() throws IOException {
        prepareSeries();
        volume = series.resolve("02.cbz");
        selectSource("02.cbz", null, null);
        direct = BookIdentity.capture(selected);
        inFolder = BookIdentity.capture(selected.withOpeningRoot(series.toString()));
        expectAccess(true);
    }

    protected final void selectSource(String open, String previous, String entry) {
        Path selection = series.resolve(open).normalize();
        selected = probe.select(selection.toFile(), root -> {
            assertEquals(selection.toString(), root);
            return Optional.ofNullable(previous).map(file -> SourceAddress.key(series.resolve(file).toString(), entry));
        }, () -> false);
    }

    protected final void crossChapters(Direction direction) {
        for (int position = 0; position < 4; position++) {
            move(direction, false);
        }
    }

    protected final void move(Direction direction, boolean wrap) {
        try (ReaderStore store = ReaderStore.disabled();
             PageSource source = PageSourceFactory.open(selected.getSourceId(), () -> false)) {
            BookProbe.validate(selected, store);
            BookNavigator navigator = new BookNavigator(selected, source.getPages(), source.getInitialPageIndex(),
                    ReaderSettings.defaults(), new SpreadPlanner(), source::shape);
            BookSelection active = BookIdentity.capture(navigator.getTarget());
            BookMap map = probe.inspect(active, source, store, () -> false);
            selected = navigator.adjacentVolume(map, direction, wrap);
        }
    }

    protected final void expectTarget(String file, String entry, String root) {
        if (file == null) {
            assertNull(selected);
            return;
        }
        String id = SourceAddress.key(series.resolve(file).toString(), entry);
        String openingRoot = root == null ? null : series.resolve(root).normalize().toString();
        assertEquals(new ReadingTarget(id, null, openingRoot), selected);
        try (ReaderStore store = ReaderStore.disabled()) {
            assertTrue(BookProbe.isAvailable(BookIdentity.capture(selected), store));
        }
    }
}
