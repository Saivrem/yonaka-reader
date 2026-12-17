package org.dustyroom.support.storage;

import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryFixture extends BasePersistenceTest {
    private final LibraryChanges changes = json("/storage/library/changes.json", LibraryChanges.class);
    private LibraryWork original;
    private LibraryWork standaloneWork;
    private LibraryImportResult result;
    private BookState progress;
    private Path file;

    private LibraryImport selection() {
        LibraryImport input = json("/storage/library/import.json", LibraryImport.class);
        input.setRoot(directory.resolve(input.getRoot()).toString());
        input.getSources().forEach(this::resolvePath);
        return input;
    }

    private void resolvePath(LibrarySource source) {
        source.setPath(directory.resolve(source.getPath()).toString());
    }

    protected final void saveHiddenProgress() throws IOException, SQLException {
        saveProgress("library");
        removeRecent(List.of(progress.getTarget()));
    }

    protected final void saveVisibleProgress() throws IOException, SQLException {
        saveProgress("overlap");
    }

    private void saveProgress(String name) throws IOException, SQLException {
        progress = book(name);
        file = writeUserBook(progress.getTarget().getSourceId());
        progress.setTarget(shelfChapter(store(), file.toString()).getTarget());
        saveOpening(progress);
        execute("set-chapter-time", changes.getLastRead(), progress.getTarget().getChapterId());
    }

    protected final void importSeries() {
        store().importWorks(List.of(selection()));
        original = store().libraryWorks().getFirst();
        assertFalse(original.getId().isBlank());
        assertTrue(original.getAddedAt() > 0);
        assertNotEquals(original.getChapters().getFirst().getId(), original.getChapters().getLast().getId());
    }

    protected final void importFirstChapter() {
        LibraryImport input = selection();
        input.setSources(List.of(input.getSources().getFirst()));
        result = store().importWorks(List.of(input));
        original = store().libraryWorks().getFirst();
    }

    protected final void importEarlierChapter() {
        LibraryImport input = selection();
        input.setSources(List.of(input.getSources().getLast()));
        result = store().importWorks(List.of(input));
    }

    protected final void addUnrelatedWork() {
        store().importWorks(List.of(standalone(changes.getOverlappingSources().getLast())));
        assertEquals(2, store().libraryWorks().size());
    }

    protected final void repeatSeries() {
        result = store().importWorks(List.of(selection()));
    }

    protected final void markLastChapterFinished() {
        store().finishChapter(original.getChapters().getLast().getId(), true);
    }

    protected final void renameSeries() {
        store().updateLibrary(original.getId(), changes.getRenamed(), "", null);
    }

    protected final void removeAllChapters() throws SQLException {
        execute("delete-chapters", original.getId());
    }

    protected final void removeSeries() {
        store().removeLibrary(original.getId());
    }

    protected final void reimportSeries() {
        LibraryWork removed = original;
        importSeries();
        assertNotEquals(removed.getId(), original.getId());

        List<String> previousIds = removed.getChapters()
                .stream()
                .map(LibraryChapter::getId)
                .toList();
        for (LibraryChapter chapter : original.getChapters()) {
            assertFalse(previousIds.contains(chapter.getId()), chapter.getId());
        }
    }

    protected final void importReleasedChapter() {
        result = store().importWorks(List.of(standalone(changes.getOverlappingSources().getFirst())));
    }

    protected final void renameBeforeOverlap() throws SQLException {
        store().updateLibrary(original.getId(), changes.getOverlappingTitle(), "", null);
        // Ensure a deterministic order even if both works are imported in the same millisecond.
        execute("set-import-time", changes.getAddedAt(), original.getId());
        original.setAddedAt(changes.getAddedAt());
    }

    protected final void importOverlappingBatch() {
        List<LibraryImport> batch = changes.getOverlappingSources()
                .stream()
                .map(this::standalone)
                .toList();
        result = store().importWorks(batch);
        if (standaloneWork == null) {
            standaloneWork = store().libraryWorks().getFirst();
            assertNotEquals(original.getId(), standaloneWork.getId());
            assertTrue(standaloneWork.getAddedAt() > original.getAddedAt());
        }
    }

    protected final void blockSecondWork() throws SQLException {
        store();
        execute("block-chapter");
    }

    protected final void importBlockedBatch() {
        store().importWorks(List.of(selection(), standalone(changes.getRejectedSource())));
    }

    protected final void assertNoStoredWorksOrChapters() throws SQLException {
        assertEmptyLibrary();
        assertEquals(0, scalar("imported-rows"), "Remaining works and chapters");
    }

    private void assertEmptyLibrary() {
        assertEquals(List.of(), store().libraryWorks());
    }

    protected final void assertImported() {
        assertSeries("imported", 0);
    }

    protected final void assertFirstBatch() {
        assertFirstChapterStored();
        assertFirstPathAdded(expectedWork("first-batch-unread", original));
    }

    protected final void assertFirstChapterStored() {
        assertSeries("first-batch", 0);
    }

    protected final void assertExpandedBatch() {
        LibraryWork expanded = store().libraryWorks().getFirst();
        assertEquals(original.getId(), expanded.getId());
        assertEquals(original.getAddedAt(), expanded.getAddedAt());
        assertEquals(original.getChapters().getLast().getId(), expanded.getChapters().getLast().getId());
        assertNotEquals(expanded.getChapters().getFirst().getId(), expanded.getChapters().getLast().getId());
        original = expanded;
        assertFirstPathAdded(expectedWork("expanded", original));
    }

    private void assertFirstPathAdded(LibraryWork expected) {
        String added = expected.getChapters().getFirst().getSource().getPath();
        assertBatch(List.of(expected), Set.of(added));
    }

    protected final void assertOnlyExistingSeriesReported() {
        assertBatch(List.of(expectedWork("imported", original)), Set.of());
    }

    private void assertBatch(List<LibraryWork> works, Set<String> addedPaths) {
        assertEquals(works, result.getWorks(), "Affected works");
        assertEquals(addedPaths, result.getAddedPaths(), "New chapter paths");
    }

    protected final void assertExpandedSeries() throws IOException {
        assertBookUntouched(file);
        assertSeries("expanded", 1);
    }

    private void assertSeries(String name, int completed) {
        LibraryWork expected = expectedWork(name, original);
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(List.of(expected), works, name);
        assertEquals(expected.getChapters().getLast(), works.getFirst().getResumeChapter());
        assertEquals(completed, works.getFirst().getCompleted());
        assertEquals(List.of(), store().recentBooks(12).getBooks());
        assertSaved(progress);
    }

    private LibraryWork expectedWork(String name, LibraryWork identity) {
        LibraryWork work = json("/storage/library/" + name + ".json", LibraryWork.class);
        work.setRoot(directory.resolve(work.getRoot()).toString());
        work.setId(identity.getId()).setAddedAt(identity.getAddedAt());
        assertEquals(work.getChapters().size(), identity.getChapters().size(), name);
        for (int index = 0; index < work.getChapters().size(); index++) {
            LibraryChapter chapter = work.getChapters().get(index);
            chapter.setId(identity.getChapters().get(index).getId());
            resolvePath(chapter.getSource());
        }
        return work;
    }

    protected final void assertOverlappingImport() throws IOException {
        assertBookUntouched(file);
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(overlappingWorks(), works);
        assertEquals(1, works.getLast().getCompleted());
        assertSaved(progress);
    }

    protected final void assertOnlyStandaloneAdded() {
        List<LibraryWork> expected = overlappingWorks();
        assertBatch(expected, Set.of(expected.getFirst().getRoot()));
    }

    protected final void assertNoPathsAddedAgain() {
        assertBatch(overlappingWorks(), Set.of());
    }

    private List<LibraryWork> overlappingWorks() {
        return List.of(expectedWork("standalone", standaloneWork), expectedWork("overlap", original));
    }

    protected final void assertStandaloneChapter() throws IOException {
        LibraryWork current = result.getWorks().getFirst();
        assertNotEquals(original.getId(), current.getId());
        assertNotEquals(progress.getTarget().getChapterId(), current.getChapters().getFirst().getId());
        assertNotNull(current.getThumbnailId());
        LibraryWork expected = expectedWork("released", current).setThumbnailId(current.getThumbnailId());
        assertFirstPathAdded(expected);
        assertEquals(List.of(expected), store().libraryWorks());
        assertClearedHistoryAndIntactBook();
    }

    protected final void assertLibraryCleared() throws IOException, SQLException {
        assertNoStoredWorksOrChapters();
        assertEquals(0, scalar("metadata-count"));
        assertClearedHistoryAndIntactBook();
    }

    protected final void assertFreshImport() throws IOException {
        assertEquals(List.of(expectedWork("after-reset", original)), store().libraryWorks());
        assertClearedHistoryAndIntactBook();
    }

    private void assertClearedHistoryAndIntactBook() throws IOException {
        assertTrue(store().recentBooks(12).getBooks().isEmpty());
        assertTrue(store().book(progress.getTarget()).isEmpty());
        assertBookUntouched(file);
    }
}
