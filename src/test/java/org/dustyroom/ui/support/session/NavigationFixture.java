package org.dustyroom.ui.support.session;

import org.dustyroom.be.iterators.ImageIteratorFactory;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class NavigationFixture extends SessionFixture {
    @TempDir
    Path directory;
    private SpreadCase pairing;

    protected static Stream<Named<SpreadCase>> pairings() {
        return Arrays.stream(json("/session/pairing.json", SpreadCase[].class))
                     .map(pairing -> Named.of(pairing.getName(), pairing));
    }

    protected void preparePairs(SpreadCase pairing) {
        this.pairing = pairing;
        prepare(pairing.getBook());
        ReaderSettings settings = ReaderSettings.defaults()
                                                .setDefaultReadingMode(pairing.getMode())
                                                .setDefaultTwoPageMode(true);
        reader.configureDefaults(settings);
    }

    protected void openFirstVolume() throws IOException {
        String[] pages = data.getPages().toArray(String[]::new);
        for (String name : data.getVolumes()) {
            ImageTestFixtures.writeZip(directory.resolve(name), pages);
        }
        start(ImageIteratorFactory::create);
        reader.configureDefaults(ReaderSettings.defaults());
        reader.open(directory.resolve(data.getVolumes().getFirst()).toFile());
    }

    protected void setBoundary(VolumeBoundary mode) {
        reader.configureDefaults(ReaderSettings.defaults().setVolumeBoundary(mode));
    }

    protected void enableAutomaticVolumeWrapping() {
        ReaderSettings settings = ReaderSettings.defaults()
                                                .setVolumeBoundary(VolumeBoundary.NEXT_VOLUME)
                                                .setWrapVolumes(true);
        reader.configureDefaults(settings);
    }

    protected void expectVolume(int number, String spread) {
        expectSpread(spread);
        Path expected = directory.resolve(data.getVolumes().get(number - 1));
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

    protected void expectPair(String step) {
        expectSpread(step, pairing.getExpected().get(step));
    }

    protected void enableSpread() {
        reader.toggleTwoPageMode();
        runInteractive();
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
