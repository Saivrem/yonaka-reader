package org.dustyroom.ui.support.thumbnails;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.ui.components.ReaderWorkspace;
import org.dustyroom.ui.components.ThumbnailPanel;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ThumbnailFixture {
    private final ThumbnailData data = json("/ui/thumbnails.json", ThumbnailData.class);
    private final List<ThumbnailRequest> pending = new ArrayList<>();
    private final List<Integer> requested = new ArrayList<>();
    private final List<Integer> opened = new ArrayList<>();
    private final BufferedImage preview = image(data.getSmallPreview());
    private final BufferedImage full = image(data.getSmallPage());
    private List<PageRef> pages = List.of();
    private ThumbnailPanel panel;
    private JList<?> list;
    private ReaderWorkspace workspace;
    private JPanel reader;
    private JPanel controls;
    private boolean returned;

    private static BufferedImage image(Dimension size) {
        return new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
    }

    protected void inSidebar(Runnable steps) {
        Edt.run(() -> {
            createPanel();
            panel.setSize(data.getSidebar());
            mount(panel, steps);
        });
    }

    protected void inWorkspace(Runnable steps) {
        Edt.run(() -> {
            createPanel();
            reader = new JPanel();
            controls = new JPanel();
            workspace = new ReaderWorkspace(panel, reader, controls, grid -> returned = !grid);
            workspace.setSize(data.getWorkspace());
            mount(workspace, steps);
        });
    }

    private void createPanel() {
        panel = new ThumbnailPanel((index, page, wanted, reply) -> {
            assertEquals(pages.get(index), page, "Requested thumbnail " + index);
            assertTrue(wanted.getAsBoolean(), "New request already cancelled for page " + index);
            assertTrue(pending.size() < data.getInitial().size(), "Cancelled requests still occupy worker slots");
            requested.add(index);
            pending.add(new ThumbnailRequest(index, wanted, reply));
        }, (number, page) -> {
            assertTrue(returned, "Restore the reader before opening the selected page");
            assertSame(pages.get(number - 1), page);
            opened.add(number);
        }, () -> {});
        list = Components.find(panel, JList.class).findFirst().orElseThrow();
    }

    private void mount(JComponent root, Runnable steps) {
        try {
            root.addNotify();
            Components.layout(root);
            steps.run();
        } finally {
            try {
                panel.setExpanded(false);
                drainCancelled();
            } finally {
                root.removeNotify();
            }
        }
    }

    private void showPages(String source) {
        pages = data.pages(source);
        panel.showPages(pages);
    }

    protected void openBook() {
        showPages("book");
        panel.showSpread(1, 1);
        Components.layout(workspace == null ? panel : workspace);
    }

    protected void checkFirstTwoRequests() {
        showPages("book");
        panel.showSpread(1, 2);
        assertEquals(data.getInitial(), requested);
        deliver(pending.remove(1));
        assertEquals(data.getAfterSecond(), requested);
    }

    protected void openMiddleSpread(boolean previewOnly) {
        pages = data.pages("book");
        int page = data.getMiddlePage();
        panel.showSpread(pages, page, page + 1, previewOnly);
        Components.layout(panel);
        assertEquals(page - 1, list.getSelectedIndex());
        Rectangle pair = list.getCellBounds(page - 1, page);
        Rectangle visible = list.getVisibleRect();
        assertTrue(pair.y >= visible.y && pair.getMaxY() <= visible.getMaxY(), "Both pages must be visible");
    }

    protected void checkVisiblePreview() {
        completeWindow();
        int page = data.getMiddlePage();
        assertEquals(List.of(page - 1, page), requested.subList(0, 2), "Reuse both preview images first");
        assertEquals(indices(list.getFirstVisibleIndex(), list.getLastVisibleIndex()), requested
                .stream()
                .sorted()
                .toList(), "Only visible pages, once each");
        requested.clear();
    }

    protected void promoteMiddleSpread() {
        int page = data.getMiddlePage();
        panel.showSpread(pages, page, page + 1, false);
    }

    protected void startVisibleRequests() {
        pages = data.pages("book");
        panel.showSpread(pages, 1, 2, true);
        Components.layout(panel);
        assertEquals(data.getInitial(), requested);
    }

    protected void pauseForReplacement() {
        panel.setOpening(true);
        assertFalse(list.isEnabled());
        panel.setGridMode(true);
        assertFalse(panel.isGridMode());
        activateSelection();
        assertTrue(opened.isEmpty());
        drainCancelled();
        assertEquals(data.getInitial(), requested);
    }

    protected void finishReplacement(boolean succeeded) {
        if (succeeded) {
            pages = data.pages("another");
            panel.showSpread(pages, 1, 2, true);
        } else {
            panel.setOpening(false);
        }
        assertTrue(list.isEnabled());
        completeWindow();
    }

    protected void refineMixedResolutionSpread(boolean delivered) {
        ThumbnailRequest first = pending.getFirst();
        ThumbnailRequest second = pending.getLast();
        if (delivered) {
            deliver(pending.removeFirst());
            assertEquals(preview.getWidth(), renderedCell(list, 0).getIcon().getIconWidth());
        }
        panel.refineSpread(mangaSpread(preview, data.getLargePreview()), mangaSpread(full, data.getLargePage()));
        panel.showSpread(pages, 1, 2, false);

        assertTrue(second.getWanted().getAsBoolean(), "The left page already has enough pixels");
        if (!delivered) {
            assertFalse(first.getWanted().getAsBoolean(), "Cancel the provisional right page");
            pending.removeFirst().getReply().accept(preview);
        }
    }

    private ViewerFrame mangaSpread(BufferedImage right, Dimension left) {
        Dimension size = data.getLargePage();
        return ViewerFrame.builder()
                          .spread(new PageSpread(image(left), right, size.width, size.width + full.getWidth(), size.height, true))
                          .firstPage(1)
                          .lastPage(2)
                          .build();
    }

    protected void checkRefinedThumbnails() {
        completeWindow(full);
        List<Integer> expected = new ArrayList<>(indices(0, list.getLastVisibleIndex() + data.getMargin()));
        expected.addFirst(0);
        assertEquals(expected, requested.stream()
                                        .sorted()
                                        .toList(), "Only the right page needs a second request");
        assertEquals(full.getWidth(), renderedCell(list, 0).getIcon().getIconWidth());
    }

    protected void invalidateVisibleRequests(boolean replaceBook) {
        if (replaceBook) {
            pages = data.pages("another");
            panel.showSpread(pages, 1, 2, true);
        } else {
            list.ensureIndexIsVisible(data.getMiddlePage() - 1);
            list.ensureIndexIsVisible(0);
        }
        assertEquals(data.getInitial(), requested, "No additional work until a cancelled request returns");
        for (ThumbnailRequest request : pending) {
            assertFalse(request.getWanted().getAsBoolean(), "Stale request " + request.getIndex());
        }
    }

    protected void completeObsoleteRequestsOutOfOrder() {
        ThumbnailRequest last = pending.removeLast();
        last.getReply().accept(null);
        ThumbnailRequest replacement = pending.getLast();
        assertEquals(list.getFirstVisibleIndex(), replacement.getIndex());
        ThumbnailRequest first = pending.removeFirst();
        first.getReply().accept(null);
        assertTrue(replacement.getWanted().getAsBoolean(), "A late reply must not cancel its replacement");
        completeWindow();
    }

    protected void checkFreshThumbnails() {
        int first = list.getFirstVisibleIndex();
        int last = list.getLastVisibleIndex();
        List<Integer> expected = new ArrayList<>(data.getInitial());
        expected.addAll(indices(first, last));
        assertEquals(expected, requested, "Each visible index should be requested once after cancellation");
        for (int index = first; index <= last; index++) {
            assertEquals(preview.getWidth(), renderedCell(list, index).getIcon().getIconWidth(), "Thumbnail " + index);
        }
    }

    private static <T> JLabel renderedCell(JList<T> list, int index) {
        T page = list.getModel().getElementAt(index);
        Component cell = list.getCellRenderer().getListCellRendererComponent(list, page, index, false, false);
        return assertInstanceOf(JLabel.class, cell);
    }

    protected void collapseAndCheckCancellation() {
        panel.setExpanded(false);
        assertFalse(panel.isGridMode());
        List<Integer> before = List.copyOf(requested);
        drainCancelled();
        assertEquals(before, requested);
    }

    protected void switchBookWhileHidden() {
        showPages("another");
        assertEquals(data.getAfterSecond(), requested);
    }

    private void drainCancelled() {
        int cancelled = pending.size();
        for (int index = 0; index < cancelled; index++) {
            ThumbnailRequest request = pending.removeFirst();
            assertFalse(request.getWanted().getAsBoolean(), "Cancelled page " + request.getIndex());
            request.getReply().accept(null);
        }
        assertTrue(pending.isEmpty(), "Collapsed panel requested a new thumbnail");
    }

    protected void revisitTopWithPreview() {
        panel.showSpread(pages, 1, 1, true);
        panel.showSpread(pages, 1, 1, false);
        completeWindow();
        assertTrue(requested.isEmpty(), "A preview should not evict the decoded margins");
    }

    protected void checkTopWindow() {
        completeWindow();
        assertEquals(indices(0, list.getLastVisibleIndex() + data.getMargin()), requested);
        requested.clear();
    }

    protected void moveToMiddleAndCheckVisibleFirst() {
        panel.showSpread(data.getMiddlePage(), data.getMiddlePage() + 1);
        checkMiddleWindow();
    }

    protected void checkMiddleWindow() {
        int first = list.getFirstVisibleIndex();
        int last = list.getLastVisibleIndex();
        completeWindow();
        List<Integer> expected = new ArrayList<>(indices(first, last));
        checkMargin(expected);
    }

    protected void checkMarginAfterPreview() {
        completeWindow();
        checkMargin(new ArrayList<>());
    }

    private void checkMargin(List<Integer> expected) {
        int first = list.getFirstVisibleIndex();
        int last = list.getLastVisibleIndex();
        for (int offset : data.getPrefetch()) {
            expected.add(offset > 0 ? last + offset : first + offset);
        }
        assertEquals(expected, requested, "Visible pages then the next and previous margins");
        requested.clear();
    }

    protected void returnToStart() {
        panel.showSpread(1, 1);
    }

    private static List<Integer> indices(int first, int last) {
        return IntStream.rangeClosed(first, last)
                .boxed()
                .toList();
    }

    private void deliver(ThumbnailRequest request) {
        deliver(request, preview);
    }

    private void deliver(ThumbnailRequest request, BufferedImage image) {
        assertTrue(request.getWanted().getAsBoolean(), "Premature cancellation for page " + request.getIndex());
        request.getReply().accept(image);
    }

    private void completeWindow() {
        completeWindow(preview);
    }

    private void completeWindow(BufferedImage image) {
        int limit = data.getPageCount();
        while (!pending.isEmpty()) {
            assertTrue(limit-- > 0, "Loading must stop at the cache window boundary");
            deliver(pending.removeFirst(), image);
        }
    }

    protected void expandGrid() {
        panel.setGridMode(true);
        Components.layout(workspace);
        assertTrue(panel.isGridMode());
        assertFalse(reader.isVisible());
        assertSame(workspace, reader.getParent(), "Hidden reader still receives theme updates");
        assertFalse(controls.isVisible());
        assertEquals(list.getCellBounds(0, 0).y, list.getCellBounds(1, 1).y);
        assertTrue(list.getCellBounds(1, 1).x > list.getCellBounds(0, 0).x);
    }

    protected void pressEnter() {
        list.setSelectedIndex(data.getEnterIndex());
        activateSelection();
        Components.layout(workspace);
        assertEquals(data.getAfterEnter(), opened);
        assertSidebarRestored();
    }

    private void activateSelection() {
        Object command = list.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
        list.getActionMap().get(command).actionPerformed(null);
    }

    private void assertSidebarRestored() {
        assertFalse(panel.isGridMode());
        assertEquals(JList.VERTICAL, list.getLayoutOrientation());
        assertTrue(reader.isVisible());
        assertTrue(controls.isVisible());
        assertSame(panel, ((BorderLayout) workspace.getLayout()).getLayoutComponent(BorderLayout.WEST));
    }

    protected void enterFullscreenWithoutBook() {
        controls.setVisible(false);
        panel.setGridMode(true);
        assertFalse(panel.isGridMode(), "Empty books cannot enter the grid");
    }

    protected void closeFullscreenGrid() {
        panel.showSpread(data.getFullscreenPage(), data.getFullscreenPage() + 1);
        expandGrid();
        panel.setGridMode(false);
        assertFalse(panel.isGridMode());
        assertFalse(controls.isVisible());
        assertTrue(opened.isEmpty());
        assertNull(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)));
    }

    protected void checkGridScrolling() {
        Rectangle viewport = list.getVisibleRect();
        assertEquals(data.getUnitIncrement(), list.getScrollableUnitIncrement(viewport, SwingConstants.VERTICAL, 1));
        viewport.translate(0, data.getPartialScroll());
        assertEquals(data.getUnitIncrement(), list.getScrollableUnitIncrement(viewport, SwingConstants.VERTICAL, -1));
        assertTrue(list.getLastVisibleIndex() > 2);
    }

    protected void narrowGridAndClick() {
        int index = data.getClickIndex();
        assertEquals(list.getCellBounds(0, 0).y, list.getCellBounds(index, index).y);
        workspace.setSize(data.getNarrow());
        Components.layout(workspace);
        Rectangle cell = list.getCellBounds(index, index);
        assertTrue(cell.y > list.getCellBounds(0, 0).y);
        list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_CLICKED, 0, 0,
                cell.x + 8, cell.y + 8, 0, 0, 1, false, MouseEvent.BUTTON1));
        assertEquals(data.getAfterClick(), opened);
        assertSidebarRestored();
    }

    protected void switchBookFromGrid() {
        panel.setGridMode(true);
        showPages("another");
        assertFalse(panel.isGridMode(), "Changing books must restore the reading workspace");
    }

    protected void abortWhileLoading() {
        AssertionError failure = new AssertionError("Abort with pending previews");
        AssertionError reported = assertThrows(AssertionError.class, () -> inSidebar(() -> {
            checkFirstTwoRequests();
            throw failure;
        }));
        assertSame(failure, reported);
    }

    protected void checkDetached() {
        Edt.run(() -> {
            assertFalse(panel.isDisplayable());
            assertTrue(pending.isEmpty());
        });
    }
}
