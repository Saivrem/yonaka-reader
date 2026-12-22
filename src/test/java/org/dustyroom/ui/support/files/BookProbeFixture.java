package org.dustyroom.ui.support.files;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.support.books.BookFixture;
import org.dustyroom.ui.navigation.BookProbe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BookProbeFixture extends BookFixture {
    private Path volume;
    private BookSelection direct;
    private BookSelection inFolder;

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
}
