package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.components.BookCard;
import org.dustyroom.ui.components.BookCoverIcon;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.components.RecentBooksPanel;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.junit.jupiter.api.BeforeEach;

import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;

import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class RecentFixture extends SwingFixture {
    private final RecentData data = json("/ui/recent.json", RecentData.class);
    private final RecentSeries series = RecentSeries.load();
    private final List<BookSelection> opened = new ArrayList<>();
    private final List<List<BookSelection>> removed = new ArrayList<>();
    private RecentBooksPanel panel;
    private JButton title;
    private Icon originalCover;

    @BeforeEach
    final void createRecentPanel() {
        Edt.run(() -> {
            panel = new RecentBooksPanel();
            panel.setHandlers(opened::add, removed::add);
        });
    }

    protected void disableGrouping() {
        Edt.run(() -> grouping().doClick(0));
    }

    protected void changeLanguage(String language) {
        Edt.run(() -> selectLanguage(language));
    }

    protected void expectGroupingOff(String label) {
        Edt.run(() -> {
            JCheckBox grouping = grouping();
            assertEquals(label, grouping.getText());
            assertEquals(label, grouping.getAccessibleContext().getAccessibleName());
            assertFalse(grouping.isSelected());
        });
    }

    private JCheckBox grouping() {
        return Components.find(panel, JCheckBox.class)
                         .findFirst()
                         .orElseThrow();
    }

    protected void showMissingBook() {
        Edt.run(() -> {
            panel.showBooks(List.of(new RecentBook(List.of(data.getSingle()), Map.of(), false, false, null)));
            title = titleButton();
            assertFalse(title.isEnabled());
            title.doClick(0);
            clickSource(cards(1).getFirst(), ReaderIconKind.FILE);
            assertTrue(opened.isEmpty());
        });
    }

    protected void removeMissingBook() {
        Edt.run(() -> remove(cards(1).getFirst(), data.getRemoveBook(), data.getBookTargets()));
    }

    protected void replaceCoverAndOpenSameButton() {
        BufferedImage cover = new BufferedImage(20, 30, BufferedImage.TYPE_INT_RGB);
        Edt.run(() -> {
            panel.showBooks(List.of(new RecentBook(List.of(data.getSingle()), Map.of(), false, true, cover)));
            assertSame(title, titleButton());
            assertTrue(title.isEnabled());
            title.doClick(0);
            assertEquals(selections(data.getBookTargets()), opened);
        });
    }

    protected void clearPanel() {
        Edt.run(() -> {
            panel.showBooks(List.of());
            assertTrue(Components.find(panel, JButton.class).findAny().isEmpty());
            assertEquals(selections(data.getBookTargets()), opened);
            expectRemoved(data.getBookTargets());
        });
    }

    protected void showGroup() {
        Edt.run(() -> {
            List<BookState> chapters = data.getChapters();
            panel.showBooks(List.of(new RecentBook(chapters, Map.of(), false, true, null)));
        });
    }

    protected void removeAllChapters() {
        Edt.run(() -> remove(cards(1).getFirst(), data.getRemoveGroup(), data.getGroupTargets()));
    }

    private JButton titleButton() {
        return titleButton(data.getHeading());
    }

    private JButton titleButton(String heading) {
        return titleButton(panel, heading);
    }

    private static JButton titleButton(Container card, String heading) {
        JButton button = Components.find(card, JButton.class)
                .filter(candidate -> heading.equals(candidate.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(heading));
        assertNull(button.getIcon(), heading);
        return button;
    }

    private List<BookCard> cards(int count) {
        List<BookCard> cards = Components
                .find(panel, BookCard.class)
                .toList();
        assertEquals(count, cards.size());
        return cards;
    }

    private static JLabel iconLabel(BookCard card, ReaderIconKind kind) {
        return Components.find(card, JLabel.class)
                .filter(JLabel::isVisible)
                .filter(label -> label.getIcon() instanceof ReaderIcon icon && icon.kind() == kind)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing icon for " + kind));
    }

    protected final void showOneVolume() {
        Edt.run(() -> panel.showBooks(List.of(series.oneChapter())));
    }

    protected final void showCoveredVolume() {
        RecentBook book = loading(series.oneChapter(), series.getThumbnailId())
                .withCover(image("/books/samples/cover.png"), true);
        Edt.run(() -> {
            panel.showBooks(List.of(book));
            title = titleButton(series.getHeading());
            originalCover = coverIcon(cards(1).getFirst());
        });
    }

    private static Icon coverIcon(BookCard card) {
        return Components.find(card, JLabel.class)
                .map(JLabel::getIcon)
                .filter(BookCoverIcon.class::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing volume cover"));
    }

    protected final RecentBook refreshVolume() {
        RecentBook pending = loading(series.oneChapter(), series.getThumbnailId());
        Edt.run(() -> panel.showBooks(List.of(pending)));
        return pending;
    }

    protected final void completeWithoutCover(RecentBook pending) {
        RecentBook completed = pending.withCover(null, true);
        assertEquals(series.getThumbnailId(), completed.getThumbnailId());
        assertFalse(completed.isCoverPending());
        Edt.run(() -> panel.showBooks(List.of(completed)));
    }

    protected final void refreshWithNewThumbnail() {
        Edt.run(() -> panel.showBooks(List.of(loading(series.oneChapter(), series.getReplacementThumbnailId()))));
    }

    protected final void addDirectReadingFirst() {
        List<RecentBook> books = series.samePath();
        List<RecentBook> pending = List.of(loading(books.getLast(), series.getDirectThumbnailId()),
                loading(books.getFirst(), series.getThumbnailId()));
        Edt.run(() -> panel.showBooks(pending));
    }

    private static RecentBook loading(RecentBook book, String thumbnailId) {
        RecentBook pending = RecentBook.forRefresh(book.getChapters(), book.getOwners(), book.isSharedPath(), book.isAvailable(),
                thumbnailId, null);
        assertTrue(pending.isCoverPending(), thumbnailId);
        return pending;
    }

    protected final void expectOriginalCover() {
        Edt.run(() -> assertSame(originalCover, coverIcon(cards(1).getFirst())));
    }

    protected final void expectOnlyLibraryCover() {
        Edt.run(() -> {
            List<BookCard> cards = cards(2);
            iconLabel(cards.getFirst(), ReaderIconKind.FILE);
            iconLabel(cards.getFirst(), ReaderIconKind.OPEN);
            iconLabel(cards.getLast(), ReaderIconKind.LIBRARY);
            coverIcon(cards.getLast());
        });
    }

    protected final void expectCoverPlaceholder() {
        Edt.run(() -> {
            assertSame(title, titleButton(series.getHeading()));
            iconLabel(cards(1).getFirst(), ReaderIconKind.OPEN);
        });
    }

    protected final void showSplitFolder() {
        Edt.run(() -> panel.showBooks(series.sameFolder()));
    }

    protected final void checkSplitCards(String language) {
        Edt.run(() -> {
            List<BookCard> cards = cards(2);
            List<String> labels = series.getSourceLabels().get(language);
            List<String> names = series.getAccessibleTitles().get(language);
            checkSource(cards.getFirst(), series.getCardTitle(), names.getFirst(), ReaderIconKind.FILE,
                    labels.getFirst(), series.getExternalHints().get(language).getFirst());
            checkSource(cards.getLast(), series.getCardTitle(), names.getLast(), ReaderIconKind.LIBRARY,
                    labels.getLast(), series.getLibraryHint().get(language));
        });
    }

    private static void checkSource(BookCard card, String heading, String accessible, ReaderIconKind kind,
                                    String caption, String hint) {
        JButton title = titleButton(card, heading);
        assertEquals(accessible, title.getAccessibleContext().getAccessibleName());
        assertEquals(hint, title.getToolTipText());
        JLabel label = iconLabel(card, kind);
        assertEquals(caption, label.getText());
        assertEquals(caption, label.getAccessibleContext().getAccessibleName());
        assertEquals(hint, label.getToolTipText());
    }

    protected final void clickSourceLabels() {
        Edt.run(() -> {
            List<BookCard> cards = cards(2);
            clickSource(cards.getFirst(), ReaderIconKind.FILE);
            clickSource(cards.getLast(), ReaderIconKind.LIBRARY);
        });
    }

    private static void clickSource(BookCard card, ReaderIconKind kind) {
        JLabel label = iconLabel(card, kind);
        label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_CLICKED, 0, 0,
                1, 1, 0, 0, 1, false, MouseEvent.BUTTON1));
    }

    protected final void checkResumedSelections() {
        List<BookSelection> expected = series.getCardSelections()
                .stream()
                .map(List::getFirst)
                .toList();
        assertEquals(expected, opened);
    }

    protected final void removeSplitCards() {
        Edt.run(() -> {
            List<String> labels = series.getClearCards();
            List<BookCard> cards = cards(labels.size());
            for (int index = 0; index < labels.size(); index++) {
                clickTrash(cards.get(index), labels.get(index));
            }
        });
    }

    protected final void checkSeparateRemovals() {
        assertEquals(series.getCardSelections(), removed);
        assertTrue(opened.isEmpty(), opened::toString);
    }

    protected final void showSameFileAndChapter() {
        Edt.run(() -> panel.showBooks(series.samePath()));
    }

    protected final void showSameFileAndFolder() {
        Edt.run(() -> panel.showBooks(List.of(new RecentBook(List.of(data.getSingle()), Map.of(), true, true, null),
                new RecentBook(List.of(data.getFolder()), Map.of(), true, true, null))));
    }

    protected final void checkFileAndFolderTargets() {
        Edt.run(() -> {
            List<BookCard> cards = cards(2);
            remove(cards.getFirst(), data.getRemoveFile(), data.getBookTargets());
            checkDetail(cards.getFirst(), series.getSharedDetails().getFirst());
            checkDetail(cards.getLast(), series.getSharedDetails().getLast());
            titleButton(cards.getFirst(), data.getFileHeading()).doClick(0);
            titleButton(cards.getLast(), data.getHeading()).doClick(0);
            assertEquals(selections(List.of(data.getBookTargets().getFirst(), data.getFolderTarget())), opened);
        });
    }

    protected final void checkSeparateTargets() {
        Edt.run(() -> {
            remove(cards(2).getFirst(), series.getRemoveShelf(), List.of(series.getTarget()));
            titleButton(series.getHeading()).doClick(0);
            titleButton(series.getDirectHeading()).doClick(0);
            assertEquals(selections(List.of(series.getTarget(), series.getDirectTarget())), opened);
        });
    }

    protected final void renameSeries() {
        Edt.run(() -> {
            panel.showBooks(List.of(series.original()));
            JButton previous = titleButton(series.getPreviousTitle());
            panel.showBooks(List.of(series.renamed()));
            assertSame(previous, titleButton(series.getHeading()));
            assertTrue(Components.find(panel, JButton.class)
                                .anyMatch(button -> button.isVisible() && series.getContinueHint().equals(button.getToolTipText())));
        });
    }

    protected final void checkResumeTarget() {
        Edt.run(() -> {
            BookCard card = cards(1).getFirst();
            checkSource(card, series.getHeading(), series.getAccessibleName(), ReaderIconKind.LIBRARY,
                    series.getSourceLabels().get("en-US").getLast(), series.getChapterHints().getFirst());
            checkDetail(card, series.getDetail());
            titleButton(series.getHeading()).doClick(0);
            assertEquals(selections(List.of(series.getTarget())), opened);
        });
    }

    private static void checkDetail(BookCard card, String detail) {
        assertTrue(Components.find(card, JLabel.class)
                             .anyMatch(label -> label.isVisible() && detail.equals(label.getText())), detail);
    }

    private static List<BookSelection> selections(List<ReadingTarget> targets) {
        return targets
                .stream()
                .map(target -> new BookSelection(target, null))
                .toList();
    }

    private void expectRemoved(List<ReadingTarget> targets) {
        assertEquals(List.of(selections(targets)), removed);
    }

    private void remove(BookCard card, String label, List<ReadingTarget> expected) {
        clickTrash(card, label);
        expectRemoved(expected);
        assertTrue(opened.isEmpty(), opened::toString);
    }

    private static void clickTrash(BookCard card, String label) {
        List<JButton> buttons = Components
                .find(card, JButton.class)
                .filter(JButton::isVisible)
                .filter(button -> button.getIcon() instanceof ReaderIcon icon && icon.kind() == ReaderIconKind.TRASH)
                .toList();
        assertEquals(1, buttons.size(), label);
        JButton trash = buttons.getFirst();
        assertEquals(label, trash.getToolTipText());
        assertEquals(label, trash.getAccessibleContext().getAccessibleName());
        trash.doClick(0);
    }
}
