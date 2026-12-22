package org.dustyroom.ui.components;

import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.view.RecentBook;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;

final class RecentBookCard extends BookCard {
    private final JButton trash;
    private final JButton chapters = new JButton();
    private RecentBook current;

    RecentBookCard(BookSelection selection, Consumer<BookSelection> open,
                   Consumer<List<BookSelection>> remove) {
        super(selection.getTarget().getSourceId(), () -> open.accept(selection), ReaderIcon.forOpening(selection.getTarget()));
        trash = iconButton(ReaderIconKind.TRASH, I18n.text("ui.remove_from_recent"), () -> remove.accept(current.getChapters()
                .stream()
                .map(current::selection)
                .toList()));
        chapters.putClientProperty("JButton.buttonType", "borderless");
        chapters.setHorizontalAlignment(SwingConstants.LEADING);
        chapters.addActionListener(_ -> showChapters(open, remove));
        setFooter(chapters, trash);
        UiText.bind(this, "content", RecentBookCard::refreshLanguage);
    }

    private void showChapters(Consumer<BookSelection> open, Consumer<List<BookSelection>> remove) {
        RecentBook book = current;
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        UiText.bind(dialog, "title", window -> window.setTitle(book.getTitleWithSource()));
        dialog.setContentPane(chapterList(dialog, book, open, remove));
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private static JScrollPane chapterList(JDialog dialog, RecentBook book, Consumer<BookSelection> open,
                                           Consumer<List<BookSelection>> remove) {
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 4));
        for (BookState chapter : book.getChapters()) {
            ReaderIcon icon = ReaderIcon.forOpening(chapter.getTarget());
            JButton entry = new JButton(icon);
            entry.setDisabledIcon(icon);
            entry.putClientProperty("html.disable", true);
            UiText.bind(entry, "chapter", button -> {
                String progress = book.chapterProgress(chapter);
                button.setText(progress);
                button.setToolTipText(RecentBook.chapterHint(progress, chapter));
            });
            entry.setHorizontalAlignment(SwingConstants.LEADING);
            entry.setEnabled(book.canSelect(chapter));
            BookSelection selection = book.selection(chapter);
            entry.addActionListener(_ -> {
                dialog.dispose();
                open.accept(selection);
            });
            JPanel row = new JPanel(new BorderLayout());
            row.add(entry, BorderLayout.CENTER);
            JButton clear = iconButton(ReaderIconKind.TRASH, null, () -> {
                dialog.dispose();
                remove.accept(List.of(selection));
            });
            UiText.bind(clear, "remove", button -> {
                String label = I18n.text("recent.clearBook", book.chapterProgress(chapter));
                button.setToolTipText(label);
                button.getAccessibleContext().setAccessibleName(label);
            });
            row.add(clear, BorderLayout.EAST);
            rows.add(row);
        }
        JPanel content = new JPanel(new BorderLayout());
        content.add(rows, BorderLayout.NORTH);
        int height = rows.getPreferredSize().height;
        // Let the viewport set the row width so long names clip before the trash button.
        content.setPreferredSize(new Dimension(0, height));
        JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(440, Math.min(400, height + 12)));
        return scroll;
    }

    private void refreshLanguage() {
        if (current != null) {
            update(current);
        }
    }

    void update(RecentBook book) {
        // Reimport can replace the thumbnail without changing the reading selection.
        boolean keepCover = current != null && book.isCoverPending()
                && book.getThumbnailId().equals(current.getThumbnailId());
        boolean changed = current == null || current.isCoverPending() || current.getCover() != book.getCover();
        if (changed && !keepCover) {
            setCover(book.getCover());
        }
        current = book;
        boolean grouped = book.getChapters().size() > 1;
        String heading = book.getTitleWithSource();
        String detail = book.getDetail();
        BookState latest = book.getState();
        String progress = book.chapterProgress(latest);
        String scope = grouped ? heading + " — " + I18n.text("recent.allChapters", book.getChapters().size()) : book.getEntryTitle();
        String label = I18n.text("recent.clearBook", scope);
        trash.setToolTipText(label);
        trash.getAccessibleContext().setAccessibleName(label);
        chapters.setVisible(grouped);
        chapters.setText(I18n.text("recent.chapters", book.getChapters().size()));
        chapters.setToolTipText(I18n.text("recent.continueChapter", progress));
        setHeading(book.getTitle(), detail, book.isAvailable(), I18n.text("recent.continue", heading, detail, book.getProgress()));
        setSource(book.getSourceLabel(), RecentBook.chapterHint(progress, latest));
        setProgress(book.getProgress(), latest.getPageNumber(), latest.getPageCount());
        setAvailability(book.isAvailable() ? "" : I18n.text("ui.moved_missing_or_unavailable"));
    }
}
