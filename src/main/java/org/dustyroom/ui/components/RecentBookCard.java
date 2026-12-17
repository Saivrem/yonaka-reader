package org.dustyroom.ui.components;

import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentSelection;
import org.dustyroom.be.models.view.RecentBook;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;

final class RecentBookCard extends BookCard {
    private final JButton trash;
    private final JButton chapters = new JButton();
    private RecentBook current;

    RecentBookCard(RecentSelection selection, Consumer<RecentSelection> open,
                   Consumer<List<ReadingTarget>> remove) {
        super(selection.getTarget().getSourceId(), () -> open.accept(selection));
        trash = iconButton(ReaderIconKind.TRASH, I18n.text("ui.remove_from_recent"), () -> remove.accept(current.getChapters()
                .stream()
                .map(BookState::getTarget)
                .toList()));
        chapters.putClientProperty("JButton.buttonType", "borderless");
        chapters.setHorizontalAlignment(SwingConstants.LEADING);
        chapters.addActionListener(_ -> showChapters(open, remove));
        setFooter(chapters, trash);
        UiText.bind(this, "content", RecentBookCard::refreshLanguage);
    }

    private void showChapters(Consumer<RecentSelection> open, Consumer<List<ReadingTarget>> remove) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), current.getTitle(),
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 4));
        for (BookState chapter : current.getChapters()) {
            ReadingTarget target = chapter.getTarget();
            String name = current.chapterTitle(chapter);
            JButton entry = new JButton();
            entry.putClientProperty("html.disable", true);
            entry.setText(name + " — " + chapter.getPageNumber() + "/" + chapter.getPageCount());
            entry.setToolTipText(target.getSourceId());
            entry.setHorizontalAlignment(SwingConstants.LEADING);
            entry.setEnabled(current.canSelect(chapter));
            RecentSelection selection = current.selection(chapter);
            entry.addActionListener(_ -> {
                dialog.dispose();
                open.accept(selection);
            });
            JPanel row = new JPanel(new BorderLayout());
            row.add(entry, BorderLayout.CENTER);
            row.add(iconButton(ReaderIconKind.TRASH, I18n.text("recent.clearBook", name), () -> {
                dialog.dispose();
                remove.accept(List.of(target));
            }), BorderLayout.EAST);
            rows.add(row);
        }
        JPanel content = new JPanel(new BorderLayout());
        content.add(rows, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(content);
        scroll.setPreferredSize(new Dimension(440, Math.min(400, rows.getPreferredSize().height + 12)));
        dialog.setContentPane(scroll);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void refreshLanguage() {
        if (current != null) {
            update(current);
        }
    }

    void update(RecentBook book) {
        current = book;
        boolean grouped = book.getChapters().size() > 1;
        String heading = book.getTitle();
        String detail = book.getDetail();
        String chapter = book.chapterTitle(book.getState());
        String scope = grouped ? heading + " — " + I18n.text("recent.allChapters", book.getChapters().size()) : book.getEntryTitle();
        String label = I18n.text("recent.clearBook", scope);
        trash.setToolTipText(label);
        trash.getAccessibleContext().setAccessibleName(label);
        chapters.setVisible(grouped);
        chapters.setText(I18n.text("recent.chapters", book.getChapters().size()));
        chapters.setToolTipText(I18n.text("recent.continueChapter", chapter));
        setHeading(heading, detail, book.isAvailable(), I18n.text("recent.continue", heading, detail, book.getProgress()));
        setProgress(book.getProgress(), book.getState().getPageNumber(), book.getState().getPageCount());
        setAvailability(book.isAvailable() ? "" : I18n.text("ui.moved_missing_or_unavailable"));
        setCover(book.getCover());
    }
}
