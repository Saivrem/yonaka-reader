package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.components.RecentBooksPanel;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.junit.jupiter.api.BeforeEach;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.ui.support.library.RecentSeries.checkOpening;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class RecentFixture extends SwingFixture {
    private final RecentData data = json("/ui/recent.json", RecentData.class);
    private final RecentSeries series = RecentSeries.load();
    private final List<ReadingTarget> opened = new ArrayList<>();
    private final List<List<BookSelection>> removed = new ArrayList<>();
    private RecentBooksPanel panel;
    private JButton title;

    @BeforeEach
    final void createRecentPanel() {
        Edt.run(() -> {
            panel = new RecentBooksPanel();
            panel.setHandlers(selection -> opened.add(selection.getTarget()), removed::add);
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
            assertTrue(opened.isEmpty());
        });
    }

    protected void removeMissingBook() {
        Edt.run(() -> remove(data.getRemoveBook(), data.getBookTargets()));
    }

    protected void replaceCoverAndOpenSameButton() {
        BufferedImage cover = new BufferedImage(20, 30, BufferedImage.TYPE_INT_RGB);
        Edt.run(() -> {
            panel.showBooks(List.of(new RecentBook(List.of(data.getSingle()), Map.of(), false, true, cover)));
            assertSame(title, titleButton());
            assertTrue(title.isEnabled());
            title.doClick(0);
            assertEquals(data.getBookTargets(), opened);
        });
    }

    protected void clearPanel() {
        Edt.run(() -> {
            panel.showBooks(List.of());
            assertTrue(Components.find(panel, JButton.class).findAny().isEmpty());
            assertEquals(data.getBookTargets(), opened);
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
        Edt.run(() -> remove(data.getRemoveGroup(), data.getGroupTargets()));
    }

    private JButton titleButton() {
        return titleButton(data.getHeading());
    }

    private JButton titleButton(String heading) {
        return Components.find(panel, JButton.class)
                .filter(button -> heading.equals(button.getText()))
                .findFirst()
                .orElseThrow();
    }

    protected final void showOneVolume() {
        Edt.run(() -> panel.showBooks(List.of(series.oneChapter())));
    }

    protected final void showSplitFolder() {
        Edt.run(() -> panel.showBooks(series.splitFolder()));
    }

    protected final void checkSplitCards(String language) {
        Edt.run(() -> {
            List<JButton> titles = Components.find(panel, JButton.class)
                    .filter(button -> button.getIcon() instanceof ReaderIcon icon && icon.kind() != ReaderIconKind.TRASH)
                    .toList();
            List<String> labels = titles
                    .stream()
                    .map(JButton::getText)
                    .toList();
            assertEquals(series.getCardTitles().get(language), labels);
            checkOpening(titles.getFirst(), ReaderIconKind.FILE, series.getExternalHints().get(language).getFirst());
            checkOpening(titles.getLast(), ReaderIconKind.LIBRARY, series.getLibraryHint().get(language));
        });
    }

    protected final void removeSplitCards() {
        Edt.run(() -> series.getClearCards().forEach(this::clickTrash));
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
                new RecentBook(List.of(data.getFolder()), Map.of(), false, true, null))));
    }

    protected final void checkFileAndFolderTargets() {
        Edt.run(() -> {
            remove(data.getRemoveFile(), data.getBookTargets());
            titleButton(data.getFileHeading()).doClick(0);
            titleButton().doClick(0);
            assertEquals(List.of(data.getBookTargets().getFirst(), data.getFolderTarget()), opened);
        });
    }

    protected final void checkSeparateTargets() {
        Edt.run(() -> {
            remove(series.getRemoveShelf(), List.of(series.getTarget()));
            titleButton(series.getShelfHeading()).doClick(0);
            titleButton(series.getDirectHeading()).doClick(0);
            assertEquals(List.of(series.getTarget(), series.getDirectTarget()), opened);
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
            JButton resume = titleButton(series.getHeading());
            assertEquals(series.getAccessibleName(), resume.getAccessibleContext().getAccessibleName());
            assertTrue(Components.find(panel, JLabel.class)
                                .anyMatch(label -> label.isVisible() && series.getDetail().equals(label.getText())));
            resume.doClick(0);
            assertEquals(List.of(series.getTarget()), opened);
        });
    }

    private void expectRemoved(List<ReadingTarget> targets) {
        List<BookSelection> selections = targets
                .stream()
                .map(target -> new BookSelection(target, null))
                .toList();
        assertEquals(List.of(selections), removed);
    }

    private void remove(String label, List<ReadingTarget> expected) {
        clickTrash(label);
        expectRemoved(expected);
        assertTrue(opened.isEmpty(), opened::toString);
    }

    private void clickTrash(String label) {
        JButton trash = Components.find(panel, JButton.class)
                .filter(button -> label.equals(button.getToolTipText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(label));
        assertEquals(label, trash.getAccessibleContext().getAccessibleName());
        trash.doClick(0);
    }
}
