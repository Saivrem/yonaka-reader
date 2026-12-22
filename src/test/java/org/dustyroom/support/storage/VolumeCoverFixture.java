package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class VolumeCoverFixture extends BasePersistenceTest {
    private final VolumeCoverData data = json("/storage/targets/volume-cover.json", VolumeCoverData.class);
    private final BookState position = data.getPosition();
    private final LibraryScanner scanner = new LibraryScanner();
    private Path root;
    private Path volume;
    private String workId;
    private String shelfCoverId;
    private byte[] shelfCover;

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
        rememberShelfCover(work.getThumbnailId());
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

    private Path thumbnail(String id) {
        return ThumbnailFiles.directory(database).resolve(id + ".png");
    }

    protected final void loseVolumeCover(boolean missing) throws IOException {
        Path cover = thumbnail(volumeCoverId());
        if (missing) {
            Files.delete(cover);
        } else {
            Files.write(cover, new byte[0]);
        }
    }

    protected final String prepareOldPreview(boolean removed) throws IOException {
        openVolume();
        String id = volumeCoverId();
        if (removed) {
            Files.delete(thumbnail(id));
        }
        return id;
    }

    protected final void truncateVolumeCover() throws IOException {
        Path cover = thumbnail(volumeCoverId());
        byte[] saved = Files.readAllBytes(cover);
        Files.write(cover, Arrays.copyOf(saved, saved.length / 2));
    }

    protected final void replaceVolumeBeforeRefresh(boolean preserveAttributes) throws IOException {
        FileTime original = Files.getLastModifiedTime(volume);
        Path backup = Files.move(volume, directory.resolve(data.getOffline()));
        if (preserveAttributes) {
            ImageTestFixtures.writeZip(volume, Map.of(data.getRenamedPage(), bytes("/books/samples/" + data.getOriginalCover())));
            Files.setLastModifiedTime(volume, original);
            assertEquals(Files.size(backup), Files.size(volume));
            assertEquals(original.toMillis(), Files.getLastModifiedTime(volume).toMillis());
            return;
        }
        writeVolume(data.getReplacementCover());
        Files.setLastModifiedTime(volume, FileTime.fromMillis(original.toMillis() - 60_000));
        assertNotEquals(original, Files.getLastModifiedTime(volume));
    }

    protected final void expectUnverifiedCoverRejected(String id, boolean open) throws IOException {
        if (open) {
            store().saveBook(position, null, true, (key, _) -> fail("Published an unverified preview " + key));
        }
        expectPreviewUnavailable(id, true);
        assertThumbnailCount(1);
    }

    protected final void restoreVolume() throws IOException {
        Files.move(directory.resolve(data.getOffline()), volume, REPLACE_EXISTING);
    }

    protected final void setCustomShelfCover() throws IOException {
        store().updateLibrary(workId, data.getSeries(), "", image("/books/samples/" + data.getReplacementCover()));
        rememberShelfCover(store().libraryWorks().getFirst().getThumbnailId());
        expectCover(store().thumbnail(shelfCoverId), data.getReplacementCover());
    }

    private void rememberShelfCover(String id) throws IOException {
        assertNotNull(id);
        shelfCoverId = id;
        shelfCover = Files.readAllBytes(thumbnail(id));
    }

    protected final void expectNoPreviewWhileDatabaseBusy(String id) throws SQLException, IOException {
        try (Connection writer = SqliteUtils.connect(database);
             Statement statement = writer.createStatement()) {
            statement.execute(sql("hold-writer"));
            assertNull(store().recentCover(position.getTarget(), id));
            assertThumbnailCount(1);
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

    private void restartOffline() throws IOException {
        String id = volumeCoverId();
        Set<Path> expected = Set.of(thumbnail(shelfCoverId), thumbnail(id));

        closeStore();
        Files.move(root, directory.resolve(data.getOffline()));
        reopen();

        try (Stream<Path> files = Files.list(ThumbnailFiles.directory(database))) {
            assertEquals(expected, files.collect(Collectors.toSet()));
        }
        assertEquals(id, volumeCoverId());
        assertEquals(shelfCoverId, store().libraryWorks().getFirst().getThumbnailId());
        assertArrayEquals(shelfCover, Files.readAllBytes(thumbnail(shelfCoverId)));
    }

    protected final void expectOriginalCoverOffline() throws IOException {
        restartOffline();
        expectCover(store().recentCover(position.getTarget()), data.getOriginalCover());
    }

    protected final void expectOriginalCoverSavedForOfflineUse(String id) throws IOException {
        expectCover(store().recentCover(position.getTarget(), id), data.getOriginalCover());
        assertEquals(id, volumeCoverId());
        expectOriginalCoverOffline();
    }

    protected final void expectReplacementOffline(String originalId) throws IOException {
        restartOffline();
        expectPreviewUnavailable(originalId, true);
        expectReplacementCover();
    }

    protected final void expectReplacementCover() throws IOException {
        expectCover(store().recentCover(position.getTarget()), data.getReplacementCover());
    }

    protected final void expectPreviewUnavailable(String id, boolean removed) {
        assertNull(store().recentCover(position.getTarget(), id));
        assertEquals(removed, Files.notExists(thumbnail(id)));
    }

    protected final void blockRemoval() throws SQLException {
        execute("reject-work-removal");
    }

    protected final void removeSeries() {
        store().removeLibrary(workId);
    }
}
