package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public abstract class NavigationFixture extends SessionFixture {
    @TempDir
    Path directory;
    private List<String> volumes = data.getVolumes();

    protected static Stream<Named<DirectBook>> directBooks() {
        return Arrays.stream(json("/session/direct-books.json", DirectBook[].class))
                     .map(book -> Named.of(book.getName(), book));
    }

    protected void openPairs(String book, ReadingMode mode) {
        prepare(book);
        ReaderSettings settings = ReaderSettings.defaults()
                                                .setDefaultReadingMode(mode)
                                                .setDefaultTwoPageMode(true);
        reader.configureDefaults(settings);
        openBook();
    }

    protected void openFirstVolume() throws IOException {
        openFirstVolume(ReaderSettings.defaults());
    }

    private void openFirstVolume(ReaderSettings settings) throws IOException {
        prepareArchives();
        reader.configureDefaults(settings);
        reader.open(directory.resolve(volumes.getFirst()).toFile());
    }

    private void prepareArchives() throws IOException {
        String[] pages = data.getPages().toArray(String[]::new);
        for (String name : volumes) {
            ImageTestFixtures.writeZip(directory.resolve(name), pages);
        }
        start(PageSourceFactory::create);
    }

    protected void openFirstArchiveInUpperCase() throws IOException {
        prepareArchives();
        openInUpperCase(volumes.getFirst());
    }

    protected void openLastImageInUpperCase() throws IOException {
        writePages(directory);
        start(PageSourceFactory::create);
        openInUpperCase(data.getPages().getLast());
    }

    private void openInUpperCase(String name) throws IOException {
        Path alias = directory.resolve(name.toUpperCase(Locale.ROOT));
        assumeTrue(Files.isRegularFile(alias) && Files.isSameFile(directory.resolve(name), alias),
                "Requires a volume with case-insensitive names");
        reader.open(alias.toFile());
    }

    protected void openSelection(DirectBook book) throws IOException {
        List<String> pages = data.getPages();
        for (String folder : book.getImageFolders()) {
            writePages(directory.resolve(folder));
        }
        for (String name : book.getArchives()) {
            ImageTestFixtures.writeZip(createParent(name), pages.toArray(String[]::new));
        }
        for (String name : book.getPdfs()) {
            ImageTestFixtures.writePdf(createParent(name), pages.size());
        }

        volumes = book.getExpectedVolumes();
        start(PageSourceFactory::create);
        setBoundary(VolumeBoundary.NEXT_VOLUME);
        reader.open(directory.resolve(book.getSelection()).toFile());
        expectVolume(1, book.getInitialPage());
    }

    private Path createParent(String name) throws IOException {
        Path file = directory.resolve(name);
        Files.createDirectories(file.getParent());
        return file;
    }

    protected void followVolumesForward() {
        for (int number = 2; number <= volumes.size(); number++) {
            reader.nextVolume();
            expectVolume(number, "first");
            reader.next();
            expectVolume(number, "second");
        }
        reader.nextVolume();
        expectVolume(volumes.size(), "second");
        expectHints("bookEnd");
    }

    protected void reopenLastVolumeFromRecent(DirectBook book) {
        reader.remember(frame());
        finishRequests();

        String sourceId = directory.resolve(volumes.getLast()).toString();
        String root = book.getOpeningRoot() == null ? null : directory.resolve(book.getOpeningRoot()).toString();
        RecentBook card = view.getRecentBooks().getFirst();
        assertEquals(new ReadingTarget(sourceId, null, root), card.getState().getTarget());

        int frames = view.frames.size();
        reader.unload();
        reader.openRecent(card.getSelection());
        expectVolume(volumes.size(), "second");
        expectFrames(frames + 1);
    }

    protected void turnPagesBackToTheBeginning() {
        for (int number = volumes.size(); number > 0; number--) {
            reader.previous();
            expectVolume(number, "first");
            reader.previous();
            if (number > 1) {
                expectVolume(number - 1, "second");
            }
        }
        expectVolume(1, "first");
        expectHints("backToStart");
        expectNoErrors();
    }

    protected void openBeforeDamagedArchive(int brokenPage, boolean twoPage) throws IOException {
        // Reading the preceding page after the error must require the original ZIP handle.
        limitCacheToOneByte();
        openFirstVolume(ReaderSettings.defaults()
                                       .setDefaultTwoPageMode(twoPage)
                                       .setVolumeBoundary(VolumeBoundary.NEXT_VOLUME));

        damageArchive(volumes.getLast(), brokenPage);
    }

    private void damageArchive(String name, int brokenPage) throws IOException {
        Path damaged = directory.resolve(name);
        byte[] broken = bytes("/books/samples/broken.txt");
        byte[] portrait = bytes("/books/samples/blue.png");
        ImageTestFixtures.writeZip(damaged, Map.of(
                data.getPages().getFirst(), brokenPage == 1 ? broken : portrait,
                data.getPages().getLast(), brokenPage == 2 ? broken : portrait));
    }

    protected void queueVolumeChanges(String damaged, boolean waitForDecode) throws IOException {
        deferCallbacks();
        openFirstVolume();
        expectVolume(1, "first");
        if (damaged != null) {
            damageArchive(damaged, 1);
        }

        reader.nextVolume();
        if (waitForDecode) {
            runInteractive();
        }
        reader.nextVolume();
    }

    protected void expectSecondVolumeRemembered() {
        reader.remember(frame());
        finishRequests();
        ReadingTarget target = new ReadingTarget(directory.resolve(volumes.getLast()).toString(), null, null);
        assertEquals(Map.of(target, data.getPositions().get("folder").setTarget(target)
                .setPageId(data.getPages().getFirst()).setPageNumber(1)), store.books);
    }

    protected void openBeforeRejectedDocument(String first, String rejected) throws IOException {
        volumes = List.of(first, rejected);
        Path source = directory.resolve(first);
        Path damaged = directory.resolve(rejected);
        if (rejected.endsWith(".pdf")) {
            ImageTestFixtures.writePdf(source, data.getPages().size());
            ImageTestFixtures.writeLockedPdf(damaged);
        } else {
            ImageTestFixtures.writeZip(source, data.getPages().toArray(String[]::new));
            Files.write(damaged, bytes("/books/samples/broken.txt"));
        }
        limitCacheToOneByte();
        start(PageSourceFactory::create);
        setBoundary(VolumeBoundary.NEXT_VOLUME);
        reader.open(source.toFile());
    }

    protected void readFirstVolume(String first, String last) {
        expectVolume(1, first);
        reader.last();
        expectVolume(1, last);
    }

    protected void advanceToDamagedVolume(boolean automatic, int attempts) {
        Runnable command = automatic ? reader::next : reader::nextVolume;
        for (int attempt = 0; attempt < attempts; attempt++) {
            command.run();
        }
    }

    protected void checkFailedSwitch(String first, String last, String error) {
        expectVolume(1, last);
        expectFrames(2);
        expectErrors(error);

        reader.previous();
        expectVolume(1, first);
        expectFrames(3);
        expectErrors(error);
    }

    protected void setBoundary(VolumeBoundary mode) {
        reader.configureDefaults(ReaderSettings.defaults().setVolumeBoundary(mode));
    }

    protected void openWrappingVolumes(boolean twoPages) throws IOException {
        openFirstVolume(ReaderSettings.defaults()
                                       .setDefaultTwoPageMode(twoPages)
                                       .setVolumeBoundary(VolumeBoundary.NEXT_VOLUME)
                                       .setWrapVolumes(true));
    }

    protected void expectVolume(int number, String spread) {
        expectSpread(spread);
        Path expected = directory.resolve(volumes.get(number - 1));
        assertEquals(expected.toString(), frame().getPageKey().sourceId(), "Volume");
    }

    protected void expectHints(String name) {
        assertEquals(data.getMessages().get(name), view.hints, "Boundary hints");
    }

    protected void expectHintsAfterStop() {
        expectVolume(1, "second");
        expectHints("both");
        expectFrames(2);
    }

    protected void expectPageCount(int count) {
        assertEquals(count, frame().getPageCount(), "Book size");
    }

    protected void enableSpread() {
        reader.toggleTwoPageMode();
        runInteractive();
    }

    protected void openBeforeBrokenPage() {
        prepare("damaged");
        breakPage(2);
        openAndDecode();
        expectFrames(1);
    }

    protected void openLandscapeInSpreadMode() {
        prepare("landscape");
        openAndDecode();
        enableSpread();
    }

    protected void expectAnimation(String layout) {
        finishRequests();
        List<Rectangle> bounds = view.animations.getLast()
                                               .stream()
                                               .map(NavigationFixture::spreadBounds)
                                               .toList();
        assertEquals(data.getAnimations().get(layout), bounds, layout);
    }

    private static Rectangle spreadBounds(AnimatedPage page) {
        assertTrue(page.isSpread());
        return new Rectangle(page.getX(), page.getY(), page.getWidth(), page.getHeight());
    }

    protected void expectAnimations(int count) {
        assertEquals(count, view.animations.size(), "Animation publications");
    }
}
