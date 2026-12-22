package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.navigation.BookProbe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.dustyroom.support.storage.MarkerFixture.replaceMarker;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class ReadingTargetFixture extends BasePersistenceTest {
    private static final List<String> OPENINGS = List.of("shelf", "file", "folder");
    private final ReadingTargetData data = archive();
    private List<Bookmark> bookmarks;
    private Path root;
    private Path file;
    private byte[] original;
    private String workId;
    private String chapterId;
    private String title;
    protected LibraryWork initial;
    private Path unrelated;
    private Path outside;
    private BookState replaced;
    private BookState replacement;

    private static ReadingTargetData archive() {
        return json("/storage/targets/archive.json", ReadingTargetData.class);
    }

    protected static Stream<Named<RecentRemoval>> removals() {
        return Arrays.stream(json("/storage/targets/remove-recent.json", RecentRemoval[].class))
                     .map(removal -> Named.of(removal.getName(), removal));
    }

    @BeforeEach
    protected final void importArchive() throws IOException {
        LibraryImport selection = data.getSelection();
        LibrarySource chapter = selection.getSources().getFirst();
        root = directory.resolve(selection.getRoot());
        file = directory.resolve(chapter.getPath());
        Files.createDirectories(file.getParent());
        ImageTestFixtures.writeZip(file, data.getPages());
        original = Files.readAllBytes(file);

        selection.setRoot(root.toString());
        chapter.setPath(file.toString());
        store().importWorks(List.of(selection));
        initial = store().libraryWorks().getFirst();
        workId = initial.getId();
        chapterId = initial.getChapters().getFirst().getId();
        title = selection.getTitle();

        LibraryWork edited = data.getEdited();
        edited.setId(workId).setAddedAt(initial.getAddedAt()).setRoot(directory.resolve(edited.getRoot()).toString());
        LibrarySource expected = edited.getChapters().getFirst().setId(chapterId).getSource();
        expected.setPath(directory.resolve(expected.getPath()).toString());
        resolvePositions(data.getPositions());
    }

    private void resolvePositions(Map<String, BookState> positions) {
        ReadingTarget direct = new ReadingTarget(file.toString(), null, null);
        positions.get("file").setTarget(direct);
        positions.get("shelf").setTarget(direct.withChapterId(chapterId));
        positions.get("folder").setTarget(direct.withOpeningRoot(root.toString()));
    }

    private Map<String, BookState> openingPositions() {
        Map<String, BookState> input = archive().getPositions();
        resolvePositions(input);
        return input;
    }

    protected final void saveAllPositions() throws SQLException {
        Map<String, BookState> input = openingPositions();
        for (String opening : OPENINGS) {
            saveOpening(input.get(opening));
        }
        execute("set-chapter-time", data.getEdited().getLastRead(), chapterId);
    }

    protected final void hideChapterAfterDirectRead() throws SQLException {
        Map<String, BookState> input = openingPositions();
        BookState chapter = input.get("shelf").setPageId(data.getPages()[0]).setPageNumber(1);
        saveOpening(chapter);
        saveOpening(input.get("file"));
        execute("set-chapter-time", 1, chapterId);
        execute("set-timestamp", 2, file.toString());

        removeRecent(List.of(chapter.getTarget()));
        assertRecent(List.of("file"), 12);
        assertSaved(chapter);
    }

    protected final void resumeChapter() {
        saveOpening(openingPositions().get("shelf"));
    }

    protected final void assertRestoredHistory() throws SQLException {
        List<String> restored = List.of("shelf", "file");
        assertRecent(restored, 12);
        assertPositions(restored);
    }

    protected final void assertIndependentPositions() throws SQLException {
        assertPositions(OPENINGS);
        assertRecent(data.getRecent(), 12);
        assertRecent(data.getRecent().subList(0, 1), 1);
        LibraryChapter resume = store().libraryWorks().getFirst().getResumeChapter();
        assertEquals(data.getEdited().getResumeChapter(), resume);
    }

    private void assertPositions(List<String> retained) throws SQLException {
        for (String opening : OPENINGS) {
            BookState state = data.getPositions().get(opening);
            Optional<BookState> expected = retained.contains(opening) ? Optional.of(state) : Optional.empty();
            assertEquals(expected, store().book(state.getTarget()), opening);
        }
        // This fixture has one chapter per work and one metadata row per direct opening.
        assertEquals(retained.size(), scalar("metadata-count"));
        int openings = retained.contains("shelf") ? retained.size() - 1 : retained.size();
        assertEquals(openings, scalar("opening-count"));
        assertCurrentSchema();
    }

    private void assertRecent(List<String> names, int limit) {
        List<BookState> expected = names
                .stream()
                .map(data.getPositions()::get)
                .toList();

        String filename = file.getFileName().toString();
        Map<String, ChapterOwner> owners = Map.of(
                "shelf", new ChapterOwner(workId, null, title, data.getSelection().getSources().getFirst().getTitle(), root.toString()),
                "file", new ChapterOwner(null, BookMarker.read(file), filename, filename, null),
                "folder", new ChapterOwner(null, BookMarker.read(root), root.getFileName().toString(), filename, null));
        Map<ReadingTarget, ChapterOwner> visible = new HashMap<>();
        for (String name : names) {
            visible.put(data.getPositions().get(name).getTarget(), owners.get(name));
        }
        assertEquals(new RecentHistory(expected, visible), store().recentBooks(limit));
    }

    protected final void editMetadata() {
        LibraryWork edited = data.getEdited();
        title = edited.getTitle();
        String previous = thumbnailId();
        store().updateLibrary(workId, title, edited.getDescription(), image(data.getCover()));
        edited.setThumbnailId(thumbnailId());
        assertNotEquals(previous, edited.getThumbnailId());
        assertTrue(Files.notExists(thumbnailPath(previous)));
    }

    protected final void verifyGeneratedCovers() throws IOException {
        assertInitialCover();
        for (String entry : OPENINGS) {
            expectCover(store().recentCover(data.getPositions().get(entry).getTarget()), data.getFirstPage());
        }
        assertThumbnailCount(OPENINGS.size());
    }

    protected final void addArtworkAndSaveKeywords() throws IOException {
        Files.write(file.resolveSibling(data.getArtworkName()), bytes(data.getCover()));
        store().saveSettings(settings(data.getArtworkProfile()));
    }

    protected final void verifyNewPreviews() throws IOException {
        assertInitialCover();
        String artwork = Path.of(data.getCover()).getFileName().toString();
        for (String opening : List.of("file", "folder")) {
            expectCover(store().recentCover(data.getPositions().get(opening).getTarget()), artwork);
        }
        expectCover(store().recentCover(data.getPositions().get("shelf").getTarget()), data.getFirstPage());
    }

    protected final void replaceDirectBook(String opening) throws IOException {
        replaced = data.getPositions().get(opening);
        saveOpening(replaced);
        Path location = replaced.getTarget().getOpeningRoot() == null ? file : root;
        replaceMarker(location, BookMarker.read(location));
        replacement = archive().getPositions().get("shelf").setTarget(replaced.getTarget());
        Map<String, byte[]> pages = new LinkedHashMap<>();
        for (String page : data.getPages()) {
            pages.put(page, bytes(data.getCover()));
        }
        ImageTestFixtures.writeZip(file, pages);
        reopen();
    }

    protected final void checkReplacementBeforeOpening() throws IOException {
        ReadingTarget target = replaced.getTarget();
        assertRecentDirect(replaced, false);
        assertEquals(Optional.empty(), store().book(target));
        assertEquals(Optional.empty(), store().lastVolume(root.toString()));
        expectCover(store().recentCover(target), data.getFirstPage());
    }

    private void assertRecentDirect(BookState expected, boolean available) {
        RecentHistory history = store().recentBooks(12);
        assertEquals(List.of(expected), history.getBooks());
        BookSelection selection = BookSelection.from(history.getBooks().getFirst(), history.getOwners());
        assertEquals(available, BookProbe.isAvailable(selection, store()));
    }

    protected final void blockReplacement() throws SQLException {
        execute("reject-replacement");
    }

    protected final void openReplacement() {
        saveOpening(replacement);
    }

    protected final void checkReplacementAfterOpening() throws IOException, SQLException {
        assertSaved(replacement);
        assertRecentDirect(replacement, true);
        assertEquals(1, scalar("opening-count"));
        assertEquals(2, scalar("metadata-count"));
        expectCover(store().recentCover(replacement.getTarget()), Path.of(data.getCover()).getFileName().toString());
        assertThumbnailCount(2);
    }

    protected final void takeBookOffline() throws IOException {
        Files.move(file, directory.resolve(file.getFileName()));
    }

    protected final void renameOnly() {
        store().updateLibrary(workId, data.getEdited().getTitle(), data.getEdited().getDescription(), null);
    }

    private void assertInitialCover() throws IOException {
        String id = thumbnailId();
        assertEquals(initial.getThumbnailId(), id);
        expectCover(store().thumbnail(id), data.getFirstPage());
    }

    protected final void assertSameArtwork() throws IOException {
        assertInitialCover();
        assertThumbnailCount(1);
    }

    protected final void loseDirectCover(String condition) throws IOException {
        BookState direct = data.getPositions().get("file");
        String marker = saveOpening(direct);
        try (Stream<Path> images = Files.list(directory.resolve("thumbs"))) {
            Path libraryCover = thumbnailPath(initial.getThumbnailId());
            Path cover = images.filter(image -> !image.equals(libraryCover)).findFirst().orElseThrow();
            if ("empty".equals(condition)) {
                Files.write(cover, new byte[0]);
            } else {
                Files.delete(cover);
            }
        }
        store().saveBook(direct, marker, false);
        assertNull(store().recentCover(direct.getTarget()));
    }

    protected final void reopenDirectCover() throws IOException {
        BookState direct = data.getPositions().get("file");
        saveOpening(direct);
        expectCover(store().recentCover(direct.getTarget()), data.getFirstPage());
        assertThumbnailCount(2);
    }

    protected final void removeAndRediscoverCover() throws IOException {
        String originalId = initial.getThumbnailId();
        Files.delete(thumbnailPath(originalId));
        assertNull(store().thumbnail(originalId));
        store().importWorks(List.of(data.getSelection()));
        assertRegeneratedCover();
    }

    protected final void emptyShelfCover() throws IOException {
        Files.write(thumbnailPath(initial.getThumbnailId()), new byte[0]);
    }

    protected final void assertRegeneratedCover() throws IOException {
        assertNotEquals(initial.getThumbnailId(), thumbnailId());
        expectCover(store().thumbnail(thumbnailId()), data.getFirstPage());
        assertThumbnailCount(1);
    }

    protected final void leaveOrphanAndUnmanagedFile() throws IOException {
        Path valid = thumbnailPath(thumbnailId());
        Files.copy(valid, thumbnailPath(data.getOrphan()));
        unrelated = Files.copy(valid, valid.resolveSibling(data.getUnmanaged()));
    }

    protected final void expectOnlyManagedOrphanRemoved() throws IOException {
        Path valid = thumbnailPath(initial.getThumbnailId());
        expectCover(store().thumbnail(initial.getThumbnailId()), data.getFirstPage());
        try (Stream<Path> files = Files.list(valid.getParent())) {
            assertEquals(Set.of(valid, unrelated), files.collect(Collectors.toSet()));
        }
        assertArrayEquals(Files.readAllBytes(valid), Files.readAllBytes(unrelated));
    }

    protected final void redirectThumbnails() throws IOException {
        Path folder = thumbnailPath(thumbnailId()).getParent();
        outside = Files.move(folder, directory.resolve(data.getOrphan()));
        Files.createSymbolicLink(folder, outside);
    }

    protected final void assertRedirectIgnored() throws IOException {
        assertNull(store().thumbnail(initial.getThumbnailId()));
        assertRejectedEdit();
        store().reset();
        Path original = outside.resolve(thumbnailPath(initial.getThumbnailId()).getFileName());
        try (Stream<Path> files = Files.list(outside)) {
            assertEquals(List.of(original), files.toList());
        }
    }

    protected final void failThumbnailWrite() throws IOException {
        withBlockedThumbnails(this::assertRejectedEdit);
    }

    protected final void openDirectlyWithBlockedThumbnails() throws IOException {
        BookState direct = data.getPositions().get("file");
        withBlockedThumbnails(() -> store().saveBook(direct, BookIdentity.current(direct.getTarget()), true,
                (id, _) -> fail("Published an unsaved preview " + id)));
    }

    protected final void assertDirectPositionWithoutPreview() {
        BookState direct = data.getPositions().get("file");
        assertSaved(direct);
        assertNull(store().recentCoverId(direct.getTarget()));
    }

    private void withBlockedThumbnails(Runnable operation) throws IOException {
        Path folder = thumbnailPath(thumbnailId()).getParent();
        Path moved = Files.move(folder, directory.resolve(data.getOrphan()));
        try {
            Files.createFile(folder);
            operation.run();
        } finally {
            Files.delete(folder);
            Files.move(moved, folder);
        }
    }

    private void assertRejectedEdit() {
        assertThrowsExactly(IllegalStateException.class, this::editMetadata);
        assertEquals(List.of(initial), store().libraryWorks());
    }

    private String thumbnailId() {
        String id = store().libraryWorks().getFirst().getThumbnailId();
        assertEquals(id, UUID.fromString(id).toString());
        return id;
    }

    private Path thumbnailPath(String id) {
        return directory.resolve("thumbs").resolve(id + ".png");
    }

    protected final void repeatImport() {
        store().importWorks(List.of(data.getSelection()));
    }

    protected final void prepareRemoval() throws SQLException {
        saveAllPositions();
        editMetadata();
        bookmarkAllPositions();
    }

    protected final void blockRemoval() throws SQLException {
        execute("reject-work-removal");
    }

    protected final void removeWork() {
        store().removeLibrary(workId);
    }

    protected final void assertWorkRemoved() throws IOException, SQLException {
        assertTrue(store().libraryWorks().isEmpty());
        assertEquals(0, scalar("imported-rows"));
        assertTrue(store().librarySource(chapterId).isEmpty());
        assertTrue(Files.notExists(thumbnailPath(data.getEdited().getThumbnailId())));
        assertThumbnailCount(2);
        assertPositions(List.of("folder", "file"));
        assertRecent(List.of("folder", "file"), 12);
        expectCover(store().recentCover(data.getPositions().get("file").getTarget()), data.getFirstPage());
        expectCover(store().recentCover(data.getPositions().get("folder").getTarget()), data.getFirstPage());
        assertOnlyDirectBookmarks();
    }

    protected final void assertReimportedArtwork() throws IOException {
        LibraryWork work = store().libraryWorks().getFirst();
        assertNotEquals(workId, work.getId());
        assertEquals(data.getSelection().getTitle(), work.getTitle());
        assertEquals("", work.getDescription());
        String id = thumbnailId();
        assertNotEquals(data.getEdited().getThumbnailId(), id);
        expectCover(store().thumbnail(id), data.getFirstPage());
        assertThumbnailCount(OPENINGS.size());
        assertRecent(List.of("folder", "file"), 12);
        assertOnlyDirectBookmarks();
    }

    protected final void assertFailedRemoval() throws IOException, SQLException {
        assertEditedBook();
        assertThumbnailCount(OPENINGS.size());
        assertEquals(bookmarks, store().bookmarks());
    }

    protected final void assertEditedBook() throws IOException, SQLException {
        assertPositions(OPENINGS);
        assertRecent(data.getRecent(), 12);
        assertMetadataAndArchive();
    }

    private void assertMetadataAndArchive() throws IOException {
        assertEquals(List.of(data.getEdited()), store().libraryWorks());
        expectCover(store().thumbnail(data.getEdited().getThumbnailId()), Path.of(data.getCover()).getFileName().toString());
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    protected final void bookmarkAllPositions() {
        BookmarkWork shelf = new BookmarkWork(root.toString(), title, data.getSelection().getSources().getFirst().getTitle());
        BookmarkWork direct = new BookmarkWork(file.toString(), data.getFileTitle(), data.getFileTitle());
        Map<String, BookmarkWork> groups = Map.of("shelf", shelf, "file", direct, "folder", direct);
        for (String opening : OPENINGS) {
            BookState state = data.getPositions().get(opening);
            BookmarkWork group = store().bookmarkWork(state.getTarget());
            assertEquals(groups.get(opening), group, opening);
            saveBookmark(data.getBookmarkNames().get(opening), group, state);
        }

        bookmarks = store().bookmarks();
        assertEquals(OPENINGS.size(), bookmarks.size());
        for (int index = 0; index < OPENINGS.size(); index++) {
            String opening = OPENINGS.get(index);
            BookmarkWork group = groups.get(opening);
            Bookmark actual = bookmarks.get(index);
            Bookmark expected = new Bookmark(actual.getId(), data.getBookmarkNames().get(opening),
                    "shelf".equals(opening) ? workId : null, group.getPath(), group.getTitle(), data.getPositions().get(opening));
            assertEquals(expected, actual, opening);
        }
    }

    protected final void removeHistory(RecentRemoval removal) throws IOException {
        List<ReadingTarget> selected = removal.getRemoved()
                .stream()
                .map(data.getPositions()::get)
                .map(BookState::getTarget)
                .toList();
        removeRecent(selected);
        assertThumbnailCount(removal.getRetained().size());
    }

    protected final void assertRemainingTargets(RecentRemoval removal) throws IOException, SQLException {
        assertPositions(removal.getRetained());
        assertRecent(removal.getRecent(), 12);
        assertMetadataAndArchive();
        assertEquals(bookmarks, store().bookmarks());
    }

    protected final void assertAllTargetsCleared() throws IOException, SQLException {
        assertThumbnailCount(0);
        assertEquals(0, scalar("imported-rows"));
        assertPositions(List.of());
        assertRecent(List.of(), 12);
        assertEquals(List.of(), store().bookmarks());
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    private void assertOnlyDirectBookmarks() throws IOException {
        assertEquals(List.of(bookmarks.get(1), bookmarks.getLast()), store().bookmarks());
        assertTrue(store().bookmark(bookmarks.getFirst().getId()).isEmpty());
        assertArrayEquals(original, Files.readAllBytes(file));
    }
}
