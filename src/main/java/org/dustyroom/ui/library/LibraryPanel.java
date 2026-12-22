package org.dustyroom.ui.library;

import com.formdev.flatlaf.FlatClientProperties;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.ui.listeners.DocumentChangeListener;
import org.dustyroom.ui.listeners.MouseClickListener;

import javax.swing.*;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class LibraryPanel extends JPanel {
    private static final int UNAVAILABLE = 4;
    private final JScrollPane collection = new JScrollPane();
    private final LibraryShelf<LibraryBookCard> shelf;
    private final LibraryController controller;
    private final JPanel body = new JPanel(new BorderLayout());
    private final JTextField search = new JTextField(18);
    private final JComboBox<String> filter = UiText.combo("ui.all", "ui.unread", "ui.reading", "ui.finished", "ui.unavailable");
    private final JComboBox<String> sort = UiText.combo("ui.title", "ui.last_read", "ui.date_added");
    private final JLabel status = UiText.label("library.emptyHint");
    private final JLabel unavailableHint = UiText.label("library.unavailableHint");
    private final JLabel workCount = new JLabel();
    private final Map<String, LibraryWork> worksById = new LinkedHashMap<>();
    private final Set<String> available = new HashSet<>();
    private final Set<String> unchecked = new HashSet<>();
    private final JTable chapters = new JTable();
    private final JScrollPane chapterScroll = new JScrollPane(chapters);
    private final JButton openSelected = button("ui.open_selected_chapter", this::openChapter);
    private LibraryWork selectedWork;

    LibraryPanel(LibraryController controller) {
        super(new BorderLayout(12, 12));
        this.controller = controller;
        shelf = new LibraryShelf<>(collection.getViewport(), this::card, controller::cancelCover);
        collection.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        collection.setViewportView(shelf);
        collection.getVerticalScrollBar().setUnitIncrement(24);
        chapters.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        chapters.setRowHeight(32);
        chapters.getSelectionModel().addListSelectionListener(_ -> openSelected.setEnabled(canOpenChapter()));
        chapters.addMouseListener(new MouseClickListener(event -> {
            if (event.getClickCount() == 2 && chapters.rowAtPoint(event.getPoint()) >= 0 && SwingUtilities.isLeftMouseButton(event)) {
                openChapter();
            }
        }));
        chapterScroll.setColumnHeaderView(chapters.getTableHeader());
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                return;
            }
            if (isShowing()) {
                controller.shown();
            } else {
                controller.invalidateCovers();
                controller.inspectionScopeChanged();
            }
        });
        setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JPanel top = new JPanel(new BorderLayout(8, 8));
        JPanel title = new JPanel(new BorderLayout(8, 0));
        JLabel heading = UiText.label("ui.library");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        title.add(heading, BorderLayout.LINE_START);
        title.add(controller.importButton(), BorderLayout.LINE_END);
        top.add(title, BorderLayout.NORTH);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        controls.add(button("ui.add_folder", controller::chooseFolder));
        controls.add(button("ui.refresh", controller::refresh));
        JLabel searchLabel = UiText.label("ui.search");
        searchLabel.setLabelFor(search);
        controls.add(searchLabel);
        UiText.accessible(search, "library.search");
        UiText.tooltip(search, "library.search");
        search.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        localizeClearButton();
        search.addPropertyChangeListener("UI", _ -> localizeClearButton());
        controls.add(search);
        controls.add(filter);
        controls.add(sort);
        top.add(controls, BorderLayout.CENTER);
        JPanel summary = new JPanel(new BorderLayout(12, 0));
        summary.add(status, BorderLayout.CENTER);
        summary.add(workCount, BorderLayout.LINE_END);
        top.add(summary, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        search.getDocument().addDocumentListener(new DocumentChangeListener(this::showCollection));
        filter.addActionListener(_ -> {
            controller.inspectionScopeChanged();
            showCollection();
        });
        sort.addActionListener(_ -> showCollection());
        UiText.bind(this, "content", LibraryPanel::render);
    }

    private void localizeClearButton() {
        // FlatLaf replaces the embedded button when the theme changes.
        for (Component child : search.getComponents()) {
            if (child instanceof JButton button && "TextField.clearButton".equals(button.getName())) {
                UiText.tooltip(button, "library.clearSearch");
                UiText.accessible(button, "library.clearSearch");
            }
        }
    }

    @Override
    public void updateUI() {
        super.updateUI();
        // Swing skips the detached shelf while showing an empty result or chapter details.
        if (collection != null && collection.getParent() == null) {
            SwingUtilities.updateComponentTreeUI(collection);
        }
        if (chapterScroll != null && chapterScroll.getParent() == null) {
            SwingUtilities.updateComponentTreeUI(chapterScroll);
        }
    }

    private static JButton button(String title, Runnable action) {
        JButton button = UiText.button(title);
        button.addActionListener(_ -> action.run());
        return button;
    }

    public void showCollection() {
        render(null, true);
    }

    void status(String text) {
        if (text.isEmpty()) {
            UiText.bind(status, "text", target -> target.setText(""));
        } else {
            UiText.text(status, text);
        }
    }

    private boolean hidden() {
        return !isVisible() || (isDisplayable() && !isShowing());
    }

    List<LibraryWork> inspectionTargets(List<LibraryWork> works) {
        if (hidden()) {
            return List.of();
        }
        if (filter.getSelectedIndex() == UNAVAILABLE || !isDisplayable()) {
            return works;
        }
        if (selectedWork != null) {
            return works
                    .stream()
                    .filter(work -> work.getId().equals(selectedWork.getId()))
                    .toList();
        }
        return shelf.window(visibleWorks(works));
    }

    void showSnapshot(LibrarySnapshot snapshot) {
        showSnapshot(snapshot, List.of(), Set.of());
    }

    void showSnapshot(LibrarySnapshot snapshot, List<LibraryWork> updates, Set<String> added) {
        showSnapshot(snapshot.getWorks(), snapshot, updates, added);
    }

    void showSnapshot(List<LibraryWork> works, LibrarySnapshot inspected, List<LibraryWork> updates, Set<String> added) {
        worksById.clear();
        available.clear();
        works.forEach(work -> worksById.put(work.getId(), work));
        unchecked.clear();
        unchecked.addAll(worksById.keySet());
        inspected.getWorks().forEach(work -> unchecked.remove(work.getId()));
        available.addAll(inspected.getAvailable());
        available.addAll(added);
        updates.forEach(this::mergeWork);
        UiText.text(workCount, "library.workCount", worksById.size());
        status("");
        render();
    }

    List<LibraryWork> pendingChecks() {
        if (hidden()) {
            return List.of();
        }
        if (selectedWork != null) {
            return unchecked.contains(selectedWork.getId()) ? List.of(selectedWork) : List.of();
        }
        Collection<LibraryWork> candidates = filter.getSelectedIndex() == UNAVAILABLE ? worksById.values() : shelf.mountedWorks();
        return candidates
                .stream()
                .filter(work -> unchecked.contains(work.getId()))
                .toList();
    }

    void applyChecks(LibrarySnapshot snapshot) {
        for (LibraryWork work : snapshot.getWorks()) {
            if (worksById.get(work.getId()) == work && unchecked.remove(work.getId())) {
                for (LibraryChapter chapter : work.getChapters()) {
                    if (snapshot.getAvailable().contains(chapter.getId())) {
                        available.add(chapter.getId());
                    } else {
                        // A drive may have disappeared since an earlier import batch.
                        available.remove(chapter.getId());
                    }
                }
            }
        }
        if (selectedWork != null) {
            refreshChapters(selectedWork);
        } else if (filter.getSelectedIndex() == UNAVAILABLE) {
            render();
        } else {
            shelf.updateMounted((card, work) -> card.update(work, available, unchecked.contains(work.getId())));
        }
    }

    boolean needsInspection(String id) {
        return !worksById.containsKey(id) || unchecked.contains(id);
    }

    LibraryWork work(String id) {
        return worksById.get(id);
    }

    // A batch contains the entire book but may only confirm some of its chapters.
    private boolean mergeWork(LibraryWork work) {
        String id = work.getId();
        boolean pending = needsInspection(id);
        LibraryWork previous = worksById.put(id, work);
        if (pending) {
            if (LibrarySnapshot.hasMissingChapters(work, available)) {
                unchecked.add(id);
            } else {
                unchecked.remove(id);
            }
        }
        return pending || !work.equals(previous);
    }

    void mergeWorks(List<LibraryWork> works, Set<String> added) {
        boolean availabilityChanged = available.addAll(added);
        int previousCount = worksById.size();
        Set<String> changed = new HashSet<>();
        for (LibraryWork work : works) {
            if (mergeWork(work) || availabilityChanged) {
                changed.add(work.getId());
            }
        }
        if (changed.isEmpty()) {
            return;
        }
        if (previousCount != worksById.size()) {
            UiText.text(workCount, "library.workCount", worksById.size());
        }

        if (hidden()) {
            return;
        }
        if (!unchecked.isEmpty()) {
            controller.scheduleInspection();
        }
        if (selectedWork != null) {
            if (changed.contains(selectedWork.getId())) {
                refreshChapters(worksById.get(selectedWork.getId()));
            }
            return;
        }
        List<LibraryWork> visible = visibleWorks(worksById.values());
        if (visible.isEmpty() && collection.getParent() == null && filter.getSelectedIndex() != UNAVAILABLE) {
            return;
        }
        if (collection.getParent() == null || visible.isEmpty()) {
            render();
            return;
        }
        shelf.mergeWorks(visible, (card, work) -> {
            if (changed.contains(work.getId())) {
                card.update(work, available, unchecked.contains(work.getId()));
            }
        });
    }

    private boolean matches(LibraryWork work, String query, int filterIndex) {
        if (!query.isEmpty()) {
            String text = work.getTitle() + " " + work.getRoot() + " " + work.getDescription();
            if (!text.toLowerCase(Locale.ROOT).contains(query)) {
                return false;
            }
        }

        return switch (filterIndex) {
            case 1 -> work.getLastRead() == 0 && work.getCompleted() == 0;
            case 2 -> {
                long completed = work.getCompleted();
                boolean started = completed > 0 || work.getLastRead() > 0;
                yield started && completed < work.getChapters().size();
            }
            case 3 -> !work.getChapters().isEmpty() && work.getCompleted() == work.getChapters().size();
            case UNAVAILABLE -> work.isBroken() || (!unchecked.contains(work.getId())
                    && LibrarySnapshot.hasMissingChapters(work, available));
            default -> true;
        };
    }

    void render() {
        render(selectedWork == null ? null : worksById.get(selectedWork.getId()));
    }

    private void render(LibraryWork selected) {
        render(selected, false);
    }

    private void render(LibraryWork selected, boolean resetScroll) {
        controller.invalidateCovers();
        body.removeAll();
        if (selected != null && LibraryBookCard.canRead(selected, available)) {
            shelf.showWorks(List.of());
            details(selected);
        } else {
            selectedWork = null;
            boolean checkingFilter = filter.getSelectedIndex() == UNAVAILABLE && !unchecked.isEmpty();
            if (checkingFilter) {
                controller.scheduleInspection();
            }
            List<LibraryWork> works = visibleWorks(worksById.values());
            shelf.showWorks(works, resetScroll);
            controller.retainCovers(shelf.mountedWorks());
            if (works.isEmpty()) {
                String label = checkingFilter ? "ui.checking_library" : "library.noMatches";
                body.add(UiText.centeredLabel(label), BorderLayout.CENTER);
            } else {
                body.add(collection, BorderLayout.CENTER);
            }
        }
        body.revalidate();
        body.repaint();
    }

    private List<LibraryWork> visibleWorks(Collection<LibraryWork> works) {
        Comparator<LibraryWork> order = switch (sort.getSelectedIndex()) {
            case 1 -> Comparator.comparingLong(LibraryWork::getLastRead).reversed();
            case 2 -> Comparator.comparingLong(LibraryWork::getAddedAt).reversed();
            default -> Comparator.comparing(LibraryWork::getTitle, String.CASE_INSENSITIVE_ORDER);
        };
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        int filterIndex = filter.getSelectedIndex();
        return works
                .stream()
                .filter(work -> matches(work, query, filterIndex))
                .sorted(order)
                .toList();
    }

    private LibraryBookCard card(LibraryWork work) {
        String id = work.getId();
        boolean checking = unchecked.contains(id);
        if (checking) {
            controller.scheduleInspection();
        }
        LibraryBookCard card = new LibraryBookCard(work, available, checking, () -> activate(worksById.get(id)),
                controller::open, () -> edit(id), () -> controller.remove(worksById.get(id)));
        if (isShowing() && work.getThumbnailId() != null) {
            controller.cover(work, card::setCover);
        }
        return card;
    }

    void edit(String id) {
        LibraryWork work = worksById.get(id);
        if (work != null && isShowing()) {
            controller.edit(work);
        }
    }

    private void activate(LibraryWork work) {
        if (work.isBroken()) {
            controller.reimport(work);
        } else {
            render(work);
            controller.inspectionScopeChanged();
        }
    }

    private void details(LibraryWork work) {
        JPanel heading = new JPanel(new GridLayout(0, 1, 4, 4));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(button("ui.library_label", () -> render(null)));
        actions.add(button("library.edit", () -> edit(work.getId())));
        actions.add(button("ui.remove_from_library", () -> controller.remove(selectedWork)));
        heading.add(actions);
        JLabel title = new JLabel();
        title.putClientProperty("html.disable", true);
        title.setText(work.getTitle());
        heading.add(title);
        if (!work.getDescription().isBlank()) {
            JTextField description = new JTextField(work.getDescription());
            description.setEditable(false);
            description.setCaretPosition(0);
            UiText.accessible(description, "library.description");
            heading.add(description);
        }
        JTextField path = new JTextField(work.getRoot());
        path.setEditable(false);
        heading.add(path);
        heading.add(unavailableHint);
        body.add(heading, BorderLayout.NORTH);
        updateChapters(work);
        body.add(chapterScroll, BorderLayout.CENTER);
        JPanel actionsBottom = new JPanel();
        actionsBottom.add(openSelected);
        actionsBottom.add(button("ui.toggle_finished", () -> {
            int row = chapters.getSelectedRow();
            if (row >= 0) {
                controller.finish(selectedWork.getChapters().get(row));
            }
        }));
        body.add(actionsBottom, BorderLayout.SOUTH);
    }

    private void refreshChapters(LibraryWork work) {
        if (LibraryBookCard.canRead(work, available)) {
            updateChapters(work);
        } else {
            render(null);
        }
    }

    private void updateChapters(LibraryWork work) {
        unavailableHint.setVisible(LibrarySnapshot.hasMissingChapters(work, available));
        JViewport viewport = chapterScroll.getViewport();
        Point position = viewport.getViewPosition();
        String selected = chapterId(chapters.getSelectedRow());
        String first = chapterId(chapters.rowAtPoint(position));
        int selectedRow = 0;
        int firstRow = 0;
        for (int row = 0; row < work.getChapters().size(); row++) {
            String id = work.getChapters().get(row).getId();
            if (id.equals(selected)) {
                selectedRow = row;
            }
            if (id.equals(first)) {
                firstRow = row;
            }
        }

        selectedWork = work;
        chapters.setModel(new LibraryChapterTableModel(work.getChapters(), available));
        chapters.setRowSelectionInterval(selectedRow, selectedRow);
        int height = chapters.getRowHeight();
        int offset = first == null ? 0 : position.y % height;
        viewport.setViewPosition(new Point(0, firstRow * height + offset));
    }

    private String chapterId(int row) {
        if (selectedWork == null || row < 0 || row >= selectedWork.getChapters().size()) {
            return null;
        }
        return selectedWork.getChapters().get(row).getId();
    }

    private boolean canOpenChapter() {
        String id = chapterId(chapters.getSelectedRow());
        return id != null && available.contains(id);
    }

    private void openChapter() {
        if (canOpenChapter()) {
            controller.open(selectedWork.getChapters().get(chapters.getSelectedRow()));
        }
    }
}
