package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public abstract class VolumeCoverFixture extends BasePersistenceTest {
    private final VolumeCoverData data = json("/storage/targets/volume-cover.json", VolumeCoverData.class);
    private final BookState position = data.getPosition();
    private final LibraryScanner scanner = new LibraryScanner();
    private Path root;
    private Path volume;
    private String workId;

    @BeforeEach
    protected final void importSeries() throws IOException {
        root = Files.createDirectory(directory.toRealPath().resolve(data.getSeries()));
        volume = root.resolve(position.getTarget().getSourceId());
        ImageTestFixtures.writeZip(root.resolve(data.getFirstVolume()), position.getPageId());
        writeVolume(data.getOriginalCover());
        ShelfFixture.importScanned(store(), scanner.rescanWork(root));

        LibraryWork work = store().libraryWorks().getFirst();
        assertEquals(2, work.getChapters().size());
        workId = work.getId();
        position.setTarget(ShelfFixture.shelfChapter(store(), volume.toString()).getTarget());
        assertThumbnailCount(1);
    }

    private void writeVolume(String image) throws IOException {
        ImageTestFixtures.writeZip(volume, Map.of(position.getPageId(), bytes("/books/samples/" + image)));
    }

    protected final void openVolume() throws IOException {
        saveOpening(position);
        assertThumbnailCount(2);
    }

    protected final String volumeCoverId() {
        String id = store().recentCoverId(position.getTarget());
        assertNotNull(id);
        return id;
    }

    protected final void loseVolumeCover(String condition) throws IOException {
        Path folder = ThumbnailFiles.directory(database);
        Path shelf = folder.resolve(store().libraryWorks().getFirst().getThumbnailId() + ".png");
        try (Stream<Path> files = Files.list(folder)) {
            Path cover = files
                    .filter(file -> !file.equals(shelf))
                    .findFirst()
                    .orElseThrow();
            switch (condition) {
                case "empty" -> Files.write(cover, new byte[0]);
                case "missing" -> Files.delete(cover);
                default -> throw new IllegalArgumentException(condition);
            }
        }
    }

    protected final void savePositionWithoutOpening() throws IOException {
        store().saveBook(position, null, false);
        assertThumbnailCount(1);
    }

    protected final void rescanAfterTimestampChange() throws IOException {
        FileTime previous = Files.getLastModifiedTime(volume);
        Files.setLastModifiedTime(volume, FileTime.fromMillis(previous.toMillis() - 60_000));
        assertNotEquals(previous, Files.getLastModifiedTime(volume));
        assertEquals(LibraryMatch.IMPORT, store().matchLibrary(scanner.rescanWork(root)));
    }

    protected final void reimportChangedVolume() throws IOException {
        writeVolume(data.getReplacementCover());
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scanner.rescanWork(root)));
        store().reimportLibrary(workId);
        assertEquals(position.getTarget(), ShelfFixture.shelfChapter(store(), volume.toString()).getTarget());
    }

    protected final void restartOffline() throws IOException {
        closeStore();
        Files.move(root, directory.resolve(data.getOffline()));
        reopen();
        assertThumbnailCount(2);
    }

    protected final void expectOriginalCover() throws IOException {
        expectCover(store().recentCover(position.getTarget()), data.getOriginalCover());
    }

    protected final void expectReplacementCover() throws IOException {
        expectCover(store().recentCover(position.getTarget()), data.getReplacementCover());
    }

    protected final void expectObsoleteCoverIgnored(String id, boolean removed) {
        assertNull(store().recentCover(position.getTarget(), id));
        assertEquals(removed, Files.notExists(ThumbnailFiles.directory(database).resolve(id + ".png")));
    }

    protected final void blockRemoval() throws SQLException {
        execute("reject-work-removal");
    }

    protected final void removeSeries() {
        store().removeLibrary(workId);
    }
}
