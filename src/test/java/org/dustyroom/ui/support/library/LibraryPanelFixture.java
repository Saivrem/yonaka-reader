package org.dustyroom.ui.support.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.components.BookCard;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.library.LibraryPanel;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.utils.UiUtils;
import org.junit.jupiter.api.AfterEach;

import java.awt.Point;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import static org.awaitility.Awaitility.await;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryPanelFixture extends LibraryPanelSession {
    protected final LibrarySnapshot firstImport = json("/ui/first-import.json", LibrarySnapshot.class);
    protected final LibrarySnapshot interrupted = json("/ui/library-interrupted.json", LibrarySnapshot.class);
    private final LibraryUpdateData updates = json("/ui/library-updates.json", LibraryUpdateData.class);
    protected final LibrarySnapshot existingSeries = updates.series();
    protected final LibrarySnapshot beforeImport = updates.getBeforeImport();
    protected final LibrarySnapshot committedSeries = updates.committedSeries();
    private final ShelfData shelf = json("/ui/shelf.json", ShelfData.class);
    protected LibraryPanel panel;
    private JPanel window;
    private LibraryWork partial;
    private JButton original;

    protected void withLibrary(ViewerTheme theme, Runnable scenario) {
        Edt.run(() -> {
            openEmptyLibrary(theme);
            scenario.run();
        });
    }

    private void openEmptyLibrary(ViewerTheme theme) {
        assertTrue(UiUtils.installTheme(theme));
        openSession(ReaderStore.disabled());
        panel = controller.panel();
        panel.setSize(shelf.getViewport());
        panel.showCollection();
    }

    protected void switchTheme(ViewerTheme theme) {
        assertTrue(UiUtils.installTheme(theme));
        SwingUtilities.updateComponentTreeUI(panel);
    }

    protected void openChapters() {
        Components.layout(panel);
        titleButton().doClick(0);
        table();
    }

    private JButton titleButton() {
        String title = firstImport.getWorks().getFirst().getTitle();
        return button(panel, title);
    }

    private static JButton button(JComponent parent, String title) {
        return Components
                .find(parent, JButton.class)
                .filter(button -> title.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing button " + title));
    }

    protected void checkOfflineCard(String status, String refresh) {
        BookCard card = inactiveCard(interrupted.getWorks().getFirst(), status);
        assertFalse(card.isEnabled());
        assertFalse(titleButton().isEnabled());
        titleButton().doClick(0);
        assertTrue(Components.find(panel, JTable.class).findAny().isEmpty());
        assertTrue(button(panel, refresh).isEnabled());
    }

    protected void checkBrokenCard(String status, String action) {
        LibraryWork work = interrupted.getWorks().getLast();
        BookCard card = inactiveCard(work, status);
        JButton title = button(card, work.getTitle());
        assertTrue(title.isEnabled());
        assertEquals(I18n.text("library.reimportTitle", work.getTitle()), title.getAccessibleContext().getAccessibleName());
        assertTrue(button(card, action).isEnabled());
    }

    private BookCard inactiveCard(LibraryWork work, String expectedStatus) {
        Components.layout(panel);
        BookCard card = Components
                .find(panel, BookCard.class)
                .filter(item -> work.getTitle().equals(cardTitle(item)))
                .findFirst()
                .orElseThrow();
        List<String> visibleLabels = Components
                .find(card, JLabel.class)
                .filter(JLabel::isVisible)
                .map(JLabel::getText)
                .filter(text -> !text.isBlank())
                .toList();
        assertEquals(List.of(expectedStatus, I18n.text("ui.unread")), visibleLabels);
        assertFalse(Components.find(card, JProgressBar.class).findFirst().orElseThrow().isEnabled());
        assertFalse(button(card, I18n.text("ui.start_reading")).isEnabled());
        JButton remove = Components
                .find(card, JButton.class)
                .filter(button -> button.getIcon() instanceof ReaderIcon icon && icon.kind() == ReaderIconKind.TRASH)
                .findFirst()
                .orElseThrow();
        assertTrue(remove.isEnabled());
        return card;
    }

    protected void checkUnavailableHint(boolean expected) {
        boolean visible = Components.find(panel, JLabel.class)
                .anyMatch(label -> label.isVisible() && I18n.text("library.unavailableHint").equals(label.getText()));
        assertEquals(expected, visible);
    }

    protected void checkPartialSelection() {
        JButton open = button(panel, I18n.text("ui.open_selected_chapter"));
        assertFalse(open.isEnabled());
        table().setRowSelectionInterval(1, 1);
        assertTrue(open.isEnabled());
    }

    protected void selectChapterAndScroll() {
        openChapters();
        Components.layout(panel);
        JTable table = table();
        table.setRowSelectionInterval(updates.getSelectedRow(), updates.getSelectedRow());
        JViewport viewport = (JViewport) table.getParent();
        viewport.setViewPosition(new Point(0, updates.getScrollY()));
        assertEquals(updates.getScrollY(), viewport.getViewPosition().y);
    }

    private JTable table() {
        return Components
                .find(panel, JTable.class)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing chapter list"));
    }

    protected void insertEarlierChapter(BiConsumer<List<LibraryWork>, Set<String>> merge) {
        LibrarySnapshot updated = updates.withEarlierChapter();
        merge.accept(updated.getWorks(), updated.getAvailable());
    }

    protected void checkChapterPositionAndAvailability() {
        Components.layout(panel);
        JTable table = table();
        List<Object> titles = IntStream
                .range(0, table.getRowCount())
                .mapToObj(row -> table.getValueAt(row, 0))
                .toList();
        assertEquals(updates.getExpectedChapters(), titles);
        for (int row = 0; row < table.getRowCount(); row++) {
            assertEquals(updates.getAvailable(), table.getValueAt(row, 2), "Availability at row " + row);
        }
        assertEquals(updates.getExpectedSelection(), table.getValueAt(table.getSelectedRow(), 0));
        JViewport viewport = (JViewport) table.getParent();
        assertEquals(updates.getExpectedScrollY(), viewport.getViewPosition().y);
    }

    protected void narrowAndSortShelf() {
        applySearch();
        checkTitles(updates.getOriginalTitles());
        original = titleButton();
    }

    private JTextField search() {
        return Components
                .find(panel, JTextField.class)
                .findFirst()
                .orElseThrow();
    }

    protected void searchAndCheckTitles(String query, String expected) {
        search().setText(query);
        checkTitles(expected == null ? List.of() : List.of(expected));
    }

    protected void checkLibraryActions(String expectedSearch, String edit, String remove) {
        Components.layout(panel);
        checkLabel(search(), expectedSearch);
        BookCard card = Components
                .find(panel, BookCard.class)
                .findFirst()
                .orElseThrow();
        List<JButton> buttons = Components
                .find(card, JButton.class)
                .filter(button -> button.getIcon() instanceof ReaderIcon)
                .toList();
        List<ReaderIconKind> icons = buttons
                .stream()
                .map(button -> ((ReaderIcon) button.getIcon()).kind())
                .toList();
        assertEquals(List.of(ReaderIconKind.EDIT, ReaderIconKind.TRASH), icons);
        checkLabel(buttons.getFirst(), edit);
        checkLabel(buttons.getLast(), remove);
    }

    private static void checkLabel(JComponent control, String expected) {
        assertEquals(expected, control.getToolTipText());
        assertEquals(expected, control.getAccessibleContext().getAccessibleName());
    }

    private List<? extends JComboBox<?>> choices() {
        return Components
                .find(panel, JComboBox.class)
                .map(choice -> (JComboBox<?>) choice)
                .toList();
    }

    private void applySearch() {
        search().setText(updates.getQuery());
        List<? extends JComboBox<?>> choices = choices();
        choices.getFirst().setSelectedItem(updates.getFilter());
        choices.getLast().setSelectedItem(updates.getSort());
    }

    private JButton clearButton() {
        return Components
                .find(search(), JButton.class)
                .findFirst()
                .orElseThrow();
    }

    protected void searchUnreadBooks() {
        checkTitles(updates.getAllTitles());
        assertFalse(clearButton().isVisible());
        applySearch();
        checkTitles(updates.getFilteredTitles());
        checkClearButton(updates.getClearSearch().get("en-US"));
    }

    protected void checkClearButtonTranslations() {
        updates.getClearSearch().forEach((language, expected) -> {
            selectLanguage(language);
            checkClearButton(expected);
        });
    }

    private void checkClearButton(String expected) {
        Components.layout(panel);
        JButton clear = clearButton();
        assertTrue(clear.isVisible());
        assertTrue(clear.getX() > search().getWidth() / 2, "Clear button inside the trailing half");
        checkLabel(clear, expected);
    }

    protected void clearSearchAndCheckShelf() {
        clearButton().doClick(0);
        assertEquals("", search().getText());
        assertFalse(clearButton().isVisible());
        List<? extends JComboBox<?>> choices = choices();
        assertEquals(updates.getFilter(), choices.getFirst().getSelectedItem());
        assertEquals(updates.getSort(), choices.getLast().getSelectedItem());
        checkTitles(updates.getClearedTitles());
    }

    protected void importBatch(BiConsumer<List<LibraryWork>, Set<String>> merge) {
        LibrarySnapshot batch = updates.getBatch();
        merge.accept(batch.getWorks(), batch.getAvailable());
    }

    protected void checkFilteredShelf() {
        checkTitles(updates.getFilteredTitles());
        assertSame(original, titleButton(), "The same cover still belongs to the work");
        openChapters();
        LibraryWork updated = updates.getBatch().getWorks().getFirst();
        assertEquals(updated.getChapters().size(), table().getRowCount());
    }

    protected void selectUnavailable() {
        choices().getFirst().setSelectedItem("ui.unavailable");
    }

    protected void interruptFilterCheck(Runnable prepare) {
        Edt.call(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            prepare.run();
            JScrollPane collection = collection();
            collection.getViewport().setExtentSize(shelf.getViewport());
            selectUnavailable();
            window = new JPanel();
            window.add(panel);
            window.addNotify();
            // Run after scheduleInspection, ahead of the worker's EDT reply.
            return CompletableFuture.runAsync(() -> {
                assertTrue(panel.isShowing());
                expectCheckingLabels(2, "Checking status and empty filter");
                window.setVisible(false);
                expectCheckingLabels(1, "Hiding the window cancels the running check");
                window.removeNotify();
            }, SwingUtilities::invokeLater);
        }).join();
    }

    private void expectCheckingLabels(int expected, String step) {
        long count = Components
                .find(panel, JLabel.class)
                .filter(label -> updates.getChecking().equals(label.getText()))
                .count();
        assertEquals(expected, count, step);
    }

    protected void restoreWindow() {
        Edt.run(() -> {
            window.addNotify();
            window.setVisible(true);
            assertTrue(panel.isShowing());
        });
    }

    protected void expectUnavailableResult(BooleanSupplier checked) {
        await("unavailable filter").until(() -> Edt.call(checked::getAsBoolean));
        Edt.run(() -> {
            expectCheckingLabels(0, "The restored filter has finished checking the library");
            long cards = Components
                    .find(panel, BookCard.class)
                    .count();
            assertEquals(1, cards);
            assertFalse(titleButton().isEnabled());
        });
    }

    protected void prepareSplitImport(String visibility) {
        partial = updates.splitSeries();
        switch (visibility) {
            case "hidden" -> panel.setVisible(false);
            case "filtered" -> search().setText(updates.getSplitVolumes().getLast());
            default -> throw new IllegalArgumentException(visibility);
        }
    }

    protected void commitFirstBatch(BiConsumer<List<LibraryWork>, Set<String>> commit) {
        List<LibraryChapter> chapters = partial.getChapters();
        Set<String> paths = chapters.subList(0, chapters.size() - 1)
                                    .stream()
                                    .map(chapter -> chapter.getSource().getPath())
                                    .collect(Collectors.toSet());
        commit.accept(List.of(partial), paths);
    }

    protected void commitLastBatch(BiConsumer<List<LibraryWork>, Set<String>> commit) {
        commit.accept(List.of(partial), Set.of(partial.getChapters().getLast().getSource().getPath()));
    }

    protected void revealSeries() {
        panel.setVisible(true);
        search().setText("");
        panel.showCollection();
        checkTitles(updates.getOriginalTitles());
    }

    protected void expectPendingSeries(List<LibraryWork> pending) {
        assertEquals(List.of(partial), pending);
    }

    protected void expectPendingBook(List<LibraryWork> pending) {
        assertEquals(firstImport.getWorks(), pending);
    }

    protected void expectNoChecks(List<LibraryWork> pending) {
        assertEquals(List.of(), pending);
    }

    protected LibrarySnapshot checkedSeries() {
        Set<String> ids = partial.getChapters()
                                 .stream()
                                 .map(LibraryChapter::getId)
                                 .collect(Collectors.toSet());
        return new LibrarySnapshot(List.of(partial), ids);
    }

    protected LibrarySnapshot disconnectedSeries() {
        return new LibrarySnapshot(List.of(partial), Set.of());
    }

    protected void expectDisconnectedSeries() {
        BookCard card = inactiveCard(partial, updates.getUnavailable());
        assertFalse(card.isEnabled());
        assertFalse(titleButton().isEnabled());
    }

    protected void expectFirstBatchAvailable() {
        expectChapterAvailability(updates.getSplitVolumes().size() - 1);
    }

    protected void expectAllChaptersAvailable() {
        expectChapterAvailability(updates.getSplitVolumes().size());
    }

    private void expectChapterAvailability(int available) {
        JTable table = table();
        assertEquals(updates.getSplitVolumes().size(), table.getRowCount());
        for (int row = 0; row < table.getRowCount(); row++) {
            String title = updates.getSplitVolumes().get(row);
            assertEquals(title, table.getValueAt(row, 0));
            String status = row < available ? updates.getAvailable() : updates.getUnavailable();
            assertEquals(status, table.getValueAt(row, 2), title);
        }
        checkUnavailableHint(available < table.getRowCount());
    }

    protected void checkPendingCard() {
        Components.layout(panel);
        assertFalse(titleButton().isEnabled());
        assertTrue(Components.find(panel, JLabel.class)
                .anyMatch(label -> updates.getChecking().equals(label.getText())));
    }

    protected void checkNoCards() {
        checkTitles(List.of());
    }

    protected void checkOriginalCard() {
        checkTitles(updates.getOriginalTitles());
        assertTrue(titleButton().isEnabled());
    }

    protected void hideShelf() {
        checkTitles(updates.getOriginalTitles());
        panel.setVisible(false);
    }

    protected void checkDeferredUpdate() {
        checkTitles(updates.getOriginalTitles());
        panel.setVisible(true);
        panel.showCollection();
        checkTitles(updates.getAllTitles());
    }

    private void checkTitles(List<String> expected) {
        Components.layout(panel);
        List<String> titles = Components
                .find(panel, BookCard.class)
                .sorted(Comparator.comparingInt(BookCard::getY).thenComparingInt(BookCard::getX))
                .map(LibraryPanelFixture::cardTitle)
                .toList();
        assertEquals(expected, titles);
    }

    private static String cardTitle(BookCard card) {
        return Components
                .find(card, JButton.class)
                .findFirst()
                .orElseThrow()
                .getText();
    }

    private JScrollPane collection() {
        return Components
                .find(panel, JScrollPane.class)
                .findFirst()
                .orElseThrow();
    }

    protected void checkShelfBackground() {
        Components.layout(panel);
        JScrollPane collection = collection();
        JViewport viewport = collection.getViewport();
        BookCard card = Components
                .find(viewport, BookCard.class)
                .findFirst()
                .orElseThrow();

        assertEquals(UIManager.getColor("Panel.background"), card.getBackground(), "Book card");
        assertEquals(UIManager.getColor("Panel.background"), viewport.getView().getBackground(), "Shelf");
        assertEquals(UIManager.getColor("Viewport.background"), viewport.getBackground(), "Viewport");
        assertEquals(UIManager.getColor("ScrollPane.background"), collection.getBackground(), "Scroll pane");
    }

    @AfterEach
    final void removeWindow() {
        if (window != null) {
            Edt.run(window::removeNotify);
        }
    }
}
