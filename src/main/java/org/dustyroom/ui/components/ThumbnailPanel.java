package org.dustyroom.ui.components;

import lombok.Getter;
import lombok.Setter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.ui.actions.RunnableAction;
import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.ui.listeners.ComponentResizeListener;
import org.dustyroom.ui.listeners.ComponentShownListener;
import org.dustyroom.ui.listeners.MouseClickListener;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * EDT-owned, virtualized list. Tracks up to two outstanding thumbnail requests.
 */
public final class ThumbnailPanel extends JPanel {
    private static final int MAX_PENDING = 2;
    private static final int PREFETCH_MARGIN = 10;
    private final JList<PageRef> list = new ThumbnailList();
    private final ThumbnailLoader loader;
    private final JScrollPane scroll = new JScrollPane(list);
    private final JButton handle = new ThumbnailHandle();
    private final Map<Integer, Icon> cache = new HashMap<>();
    private final JPanel rail = new JPanel(new GridBagLayout());
    private final JButton gridButton = new JButton(new ReaderIcon(ReaderIconKind.PAGE_GRID, 16));
    private final BiConsumer<Integer, PageRef> navigate;
    @Setter
    private Consumer<Boolean> gridChanged = _ -> {
    };
    private boolean fullscreen;
    @Getter
    private boolean gridMode;
    @Getter
    private boolean opening;
    private boolean expanded;
    private boolean renderingSerialized;
    private List<PageRef> pages = List.of();
    private boolean updating;
    private boolean followSelection;
    private int windowStart, windowEnd = -1;
    private final Map<AtomicBoolean, Integer> pending = new HashMap<>();
    private int first = -1, last = -1;

    public ThumbnailPanel(ThumbnailLoader loader, BiConsumer<Integer, PageRef> navigate, Runnable hide) {
        super(new BorderLayout());
        this.loader = loader;
        this.navigate = navigate;

        UiText.tooltip(gridButton, "ui.expand_page_grid");
        UiText.accessible(gridButton, "ui.expand_page_grid");
        gridButton.addActionListener(_ -> setGridMode(!gridMode));
        gridButton.setEnabled(false);
        gridButton.putClientProperty("JButton.buttonType", "toolBarButton");
        gridButton.setVisible(false);
        list.setFixedCellHeight(228);
        list.setFixedCellWidth(160);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiText.accessible(list, "ui.book_pages");
        list.setCellRenderer(new ThumbnailCellRenderer(cache, () -> first, () -> last, () -> gridMode));
        list.addMouseListener(new MouseClickListener(e -> {
            int index = list.locationToIndex(e.getPoint());
            if (SwingUtilities.isLeftMouseButton(e) && index >= 0 && list.getCellBounds(index, index).contains(e.getPoint())) {
                openPage(index);
            }
        }));
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openPage");
        list.getActionMap().put("openPage", new RunnableAction(I18n.text("ui.open_page"), () -> {
            if (list.getSelectedIndex() >= 0) {
                openPage(list.getSelectedIndex());
            }
        }));

        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().addChangeListener(_ -> pump());
        scroll.getViewport().addComponentListener(new ComponentResizeListener(this::pump));
        add(scroll, BorderLayout.CENTER);
        rail.setPreferredSize(new Dimension(16, 0));
        handle.setPreferredSize(new Dimension(16, 72));
        handle.setBorderPainted(false);
        handle.setContentAreaFilled(false);
        handle.setFocusPainted(false);
        handle.setRolloverEnabled(true);
        handle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        handle.addActionListener(_ -> hide.run());
        rail.add(handle);
        add(rail, BorderLayout.EAST);
        add(gridButton, BorderLayout.SOUTH);
        UiText.bind(this, "labels", ThumbnailPanel::refreshLanguage);
        setExpanded(true);
        addComponentListener(new ComponentShownListener(() -> {
            followSelection = true;
            pump();
        }));
    }

    public void setFullscreen(boolean fullscreen) {
        this.fullscreen = fullscreen;
        updateGridButton();
    }

    private void refreshLanguage() {
        gridButton.setText(gridMode ? I18n.text("ui.back_to_reader") : null);
        gridButton.setIcon(new ReaderIcon(gridMode ? ReaderIconKind.PREVIOUS : ReaderIconKind.PAGE_GRID, 16));
        gridButton.setToolTipText(gridMode ? I18n.text("ui.return_to_reader") : I18n.text("ui.expand_page_grid"));
        gridButton.getAccessibleContext().setAccessibleName(gridButton.getToolTipText());
        String label = expanded ? I18n.text("ui.hide_thumbnails") : I18n.text("ui.show_thumbnails");
        handle.setToolTipText(label);
        handle.getAccessibleContext().setAccessibleName(label);
    }

    private void updateGridButton() {
        gridButton.setVisible(gridMode || (fullscreen && expanded));
    }

    public void setGridMode(boolean gridMode) {
        if (this.gridMode == gridMode || (gridMode && (opening || pages.isEmpty()))) {
            return;
        }
        this.gridMode = gridMode;
        followSelection = true;
        if (gridMode) {
            setExpanded(true);
        }
        list.setLayoutOrientation(gridMode ? JList.HORIZONTAL_WRAP : JList.VERTICAL);
        list.setVisibleRowCount(gridMode ? -1 : 8);
        if (!gridMode) {
            list.setFixedCellWidth(160);
        }
        rail.setVisible(!gridMode);
        refreshLanguage();
        updateGridButton();
        gridChanged.accept(gridMode);
        revalidate();
        repaint();
        SwingUtilities.invokeLater(() -> {
            pump();
            if (this.gridMode) {
                list.requestFocusInWindow();
            }
        });
    }

    private void openPage(int index) {
        if (opening || index < 0 || index >= pages.size()) {
            return;
        }
        setGridMode(false);
        navigate.accept(index + 1, pages.get(index));
    }

    public void setExpanded(boolean expanded) {
        if (this.expanded == expanded) {
            return;
        }
        this.expanded = expanded;
        if (!expanded) {
            cancelPendingRequests();
            setGridMode(false);
        }
        updateGridButton();
        scroll.setVisible(expanded);
        setPreferredSize(new Dimension(expanded ? 200 : 16, 0));
        refreshLanguage();
        revalidate();
        repaint();
        if (expanded) {
            followSelection = true;
            SwingUtilities.invokeLater(this::pump);
        }
    }

    private void cancelPendingRequests() {
        pending.keySet().forEach(wanted -> wanted.set(false));
    }

    /** Keep the old list for rollback, without letting it request or select pages from the next source. */
    public void setOpening(boolean opening) {
        if (this.opening == opening) {
            return;
        }
        this.opening = opening;
        list.setEnabled(!opening);
        gridButton.setEnabled(!opening && !pages.isEmpty());
        if (opening) {
            cancelPendingRequests();
            setGridMode(false);
            // A cancelled read may have returned null just before the opening notification.
            cache.values().removeIf(icon -> icon.getIconWidth() < 0);
        } else {
            pump();
        }
    }

    /**
     * Set the current spread before the first thumbnail request, including on a resumed page.
     * A serialized renderer shares one worker with reading, so request only visible thumbnails.
     */
    public void showSpread(List<PageRef> newPages, int firstPage, int lastPage, boolean renderingSerialized) {
        this.renderingSerialized = renderingSerialized;
        boolean replace = pages != newPages;
        updating = true;
        try {
            setOpening(false);
            if (replace) {
                setGridMode(false);
                cancelPendingRequests();
                pages = newPages;
                gridButton.setEnabled(!newPages.isEmpty());
                cache.clear();
                list.setModel(new PageListModel(List.copyOf(newPages)));
            }
            if (replace || first != firstPage - 1 || last != lastPage - 1) {
                first = firstPage - 1;
                last = lastPage - 1;
                list.setSelectedIndex(first);
                followSelection = first >= 0;
            }
        } finally {
            updating = false;
        }
        list.repaint();
        pump();
    }

    private void followCurrent() {
        // The old list may still be empty or shorter than the destination page.
        // JViewport fires synchronous change notifications while updating the view size.
        updating = true;
        try {
            scroll.getViewport().doLayout();
            Rectangle spread = list.getCellBounds(first, last);
            if (spread != null && spread.height <= list.getVisibleRect().height) {
                list.scrollRectToVisible(spread);
            } else {
                list.ensureIndexIsVisible(first);
            }
            followSelection = false;
        } finally {
            updating = false;
        }
    }

    private void pump() {
        if (opening || updating || !expanded || !isShowing() || pages.isEmpty() || scroll.getViewport().getViewRect().isEmpty()) {
            return;
        }
        if (followSelection && first >= 0) {
            followCurrent();
        }
        int start = list.getFirstVisibleIndex(), end = list.getLastVisibleIndex();
        if (start < 0 || end < start) {
            return;
        }
        // Keep completed icons for a quick scroll back, even when they no longer merit a read.
        windowStart = Math.max(0, start - PREFETCH_MARGIN);
        windowEnd = Math.min(pages.size() - 1, end + PREFETCH_MARGIN);
        cache.keySet().removeIf(index -> index < windowStart || index > windowEnd);

        int requestStart = renderingSerialized ? start : windowStart;
        int requestEnd = renderingSerialized ? end : windowEnd;
        pending.forEach((wanted, index) -> {
            if (index < requestStart || index > requestEnd) {
                wanted.set(false);
            }
        });
        // Visible pages first, then alternate forward/backward by distance from the viewport.
        for (int index = start; index <= end && pending.size() < MAX_PENDING; index++) {
            request(index);
        }
        if (renderingSerialized) {
            return;
        }
        for (int distance = 1; distance <= PREFETCH_MARGIN && pending.size() < MAX_PENDING; distance++) {
            if (end + distance <= windowEnd) {
                request(end + distance);
            }
            if (start - distance >= windowStart && pending.size() < MAX_PENDING) {
                request(start - distance);
            }
        }
    }

    private void request(int index) {
        if (cache.containsKey(index)) {
            return;
        }
        // A cancelled request keeps its worker slot until completion, but no longer owns this index.
        for (Map.Entry<AtomicBoolean, Integer> request : pending.entrySet()) {
            if (request.getValue() == index && request.getKey().get()) {
                return;
            }
        }
        AtomicBoolean wanted = new AtomicBoolean(true);
        pending.put(wanted, index);
        loader.load(index, pages.get(index), wanted::get, image -> {
            if (pending.remove(wanted) == null) {
                return;
            }
            if (expanded && isShowing() && wanted.get() && index >= windowStart && index <= windowEnd) {
                // Empty icon marks an unreadable page; retry only if it leaves and re-enters the window.
                cache.put(index, image == null ? new ImageIcon() : new ThumbnailIcon(image));
                list.repaint(list.getCellBounds(index, index));
            }
            pump();
        });
    }
}
