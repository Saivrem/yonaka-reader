package org.dustyroom.ui.components;

import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;

import javax.swing.*;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Small, bounded shelf; cover updates preserve keyboard focus on existing cards.
 */
public final class RecentBooksPanel extends JPanel {
    private final JCheckBox groupByFolder = UiText.checkbox("ui.group_archives_by_folder", true);
    private final BookCardGrid cards = new BookCardGrid();
    private final JLabel empty = UiText.label("ui.your_recently_read_books_will_appear_here");
    private final Map<ReadingTarget, RecentBookCard> entries = new LinkedHashMap<>();
    private Consumer<ReadingTarget> open = _ -> {
    };
    private Consumer<List<ReadingTarget>> remove = _ -> {
    };

    public RecentBooksPanel() {
        super(new BorderLayout(0, 14));
        JLabel heading = UiText.label("ui.home");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        JPanel header = new JPanel(new BorderLayout());
        header.add(heading, BorderLayout.WEST);
        header.add(groupByFolder, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        add(empty, BorderLayout.CENTER);
        setMaximumSize(new Dimension(760, Integer.MAX_VALUE));
    }

    void fitShelf(int width, int height) {
        cards.fit(width, height - 288, 6);
        if (width != getMaximumSize().width) {
            setMaximumSize(new Dimension(width, Integer.MAX_VALUE));
            revalidate();
        }
    }

    public void setGrouping(boolean grouped, Consumer<Boolean> change) {
        groupByFolder.setSelected(grouped);
        groupByFolder.addActionListener(_ -> change.accept(groupByFolder.isSelected()));
    }

    public void setHandlers(Consumer<ReadingTarget> open, Consumer<List<ReadingTarget>> remove) {
        this.open = open;
        this.remove = remove;
    }

    public void showBooks(List<RecentBook> books) {
        List<ReadingTarget> targets = books
                .stream()
                .map(RecentBook::getState)
                .map(BookState::getTarget)
                .toList();
        if (!targets.equals(List.copyOf(entries.keySet()))) {
            entries.clear();
            cards.removeAll();
            for (ReadingTarget target : targets) {
                RecentBookCard card = new RecentBookCard(target, alsoInFolder(target, targets),
                        value -> open.accept(value), values -> remove.accept(values));
                entries.put(target, card);
                cards.addCard(card);
            }
        }
        for (RecentBook book : books) {
            entries.get(book.getState().getTarget()).update(book);
        }
        remove(empty);
        remove(cards);
        add(books.isEmpty() ? empty : cards, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private static boolean alsoInFolder(ReadingTarget target, List<ReadingTarget> targets) {
        if (target.getChapterId() != null || target.getOpeningRoot() != null) {
            return false;
        }
        return targets
                .stream()
                .anyMatch(other -> other.getOpeningRoot() != null && other.getSourceId().equals(target.getSourceId()));
    }
}
