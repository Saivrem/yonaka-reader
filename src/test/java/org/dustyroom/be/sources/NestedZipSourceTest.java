package org.dustyroom.be.sources;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.sources.support.NestedChapterFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class NestedZipSourceTest extends NestedChapterFixture {
    @Test
    void indexesOnlyImagesInsideTheSelectedChapterInNaturalOrder() {
        openChapter("Book/01.zip");

        expectChapterContents();
        expectInitialShape(4, 6);
        assertBlue(loadInitialPage().getImage());
    }

    @Test
    void identicalImageNamesInOtherChaptersAreForeignPages() {
        openChapter("Book/01.zip");
        try (PageSource other = chapter("Book/02.cbz", () -> false)) {
            PageRef foreign = other.getPages().getFirst();
            assertNotEquals(reader.getPages().getFirst().getKey(), foreign.getKey());
            expectUnreadable(foreign);
        }
    }

    @Test
    void detachedReadCanStartAfterClosingTheChapter() {
        openChapter("Book/01.zip");
        Supplier<Picture> read = reader.detachedLoad(reader.getPages().getFirst());
        reader.close();

        assertBlue(read.get().getImage());
    }

    @Test
    void detachedPreviewKeepsTheChapterUntilItsStreamCloses() {
        openChapter("Book/01.zip");

        finishPreviewWhileClosing();
    }

    @Test
    void cancelledPreviewDoesNotInvalidateTheActiveChapter() {
        openChapter("Book/01.zip");
        Supplier<Picture> preview = reader.detachedLoad(reader.getPages().getFirst(), 80, 80, () -> true);

        assertThrowsExactly(CancellationException.class, preview::get);
        assertBlue(loadInitialPage().getImage());
    }

    @Test
    void rejectsAChangedOuterDocumentBeforeReopening() throws IOException {
        openChapter("Book/01.zip");

        expectObsoletePreview();
    }

    @ParameterizedTest(name = "Explicit file selection: {0}")
    @ValueSource(booleans = {true, false})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void detachedReadRejectsALinkToTheOriginalArchive(boolean direct) throws IOException {
        openSelection(container, direct ? container : null);

        expectLinkedPreviewRejected();
    }

    @ParameterizedTest(name = "Selected alias is a folder: {0}")
    @ValueSource(booleans = {true, false})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void directSelectionAllowsAnAliasInTheChosenPath(boolean folder) throws IOException {
        openAliasedChapter(folder);

        expectAliasedPage();
    }

    @ParameterizedTest(name = "Library selection: {0}")
    @ValueSource(booleans = {true, false})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void neverFollowsAnUnselectedDirectoryAlias(boolean library) throws IOException {
        expectUnselectedAliasRejected(library);
    }

    @Test
    void lazyGifReopensAfterTheChapterIsClosed() throws IOException {
        openChapter("Book/03.zip");
        AnimationClip clip = animation();
        reader.close();

        expectFrames("retained", clip);
        expectFrames("retained", clip);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/nested/failures.csv")
    void rejectsMissingOrInvalidChaptersWithoutLeakingACopy(String entry, String message) {
        expectContainerFailure(message, assertThrowsExactly(PageSourceException.class, () -> openChapter(entry)));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/nested/cancellation.csv")
    void releasesCancelledChapters(String name, int step) {
        BooleanSupplier cancelled = cancelOn(step);

        assertThrowsExactly(CancellationException.class, () -> reader = chapter("Book/01.zip", cancelled), name);
    }

    private void openChapter(String entry) {
        reader = chapter(entry, () -> false);
    }

    private NestedZipSource chapter(String entry, BooleanSupplier cancelled) {
        return new NestedZipSource(container.toFile(), entry, null, cancelled, copies);
    }
}
