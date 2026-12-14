package org.dustyroom.ui.support.thumbnails;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.ui.components.ReaderWorkspace;
import org.dustyroom.ui.components.ThumbnailPanel;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;

import java.awt.BorderLayout;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ThumbnailFixture {
    private final ThumbnailData data = json("/ui/thumbnails.json", ThumbnailData.class);
    private final List<ThumbnailRequest> pending = new ArrayList<>();
    private final List<Integer> requested = new ArrayList<>();
    private final List<Integer> opened = new ArrayList<>();
    private final BufferedImage preview = new BufferedImage(2, 4, BufferedImage.TYPE_INT_ARGB);
    private List<PageRef> pages = List.of();
    private ThumbnailPanel panel;
    private JList<?> list;
    private ReaderWorkspace workspace;
    private JPanel reader;
    private JPanel controls;
    private boolean returned;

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
            requested.add(index);
            pending.add(new ThumbnailRequest(index, wanted, reply));
        }, page -> {
            assertTrue(returned, "Restore the reader before opening the selected page");
            opened.add(page);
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

    protected void checkTopWindow() {
        completeWindow();
        assertEquals(indices(0, list.getLastVisibleIndex() + data.getMargin()), requested);
        requested.clear();
    }

    protected void moveToMiddleAndCheckVisibleFirst() {
        panel.showSpread(data.getMiddlePage(), data.getMiddlePage() + 1);
        int first = list.getFirstVisibleIndex();
        int last = list.getLastVisibleIndex();
        completeWindow();
        List<Integer> expected = new ArrayList<>(indices(first, last));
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
        assertTrue(request.getWanted().getAsBoolean(), "Premature cancellation for page " + request.getIndex());
        request.getReply().accept(preview);
    }

    private void completeWindow() {
        int limit = data.getPageCount();
        while (!pending.isEmpty()) {
            assertTrue(limit-- > 0, "Loading must stop at the cache window boundary");
            deliver(pending.removeFirst());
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
        Object command = list.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
        list.getActionMap().get(command).actionPerformed(null);
        Components.layout(workspace);
        assertEquals(data.getAfterEnter(), opened);
        assertSidebarRestored();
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
