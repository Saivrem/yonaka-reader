package org.dustyroom.ui.components;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.Bookmark;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.LongConsumer;

public final class BookmarkPanel extends JPanel {
    private final JPanel rows = new JPanel();
    private final JButton clear = new JButton(I18n.text("bookmarks.clear"));

    public BookmarkPanel(LongConsumer remove, Runnable clearAll, List<Bookmark> bookmarks) {
        super(new BorderLayout(8, 8));
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(rows);
        scroll.setPreferredSize(new Dimension(430, 280));
        add(scroll);
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEADING));
        footer.add(clear);
        add(footer, BorderLayout.SOUTH);
        clear.addActionListener(_ -> {
            Object[] choices = {I18n.text("bookmarks.delete"), I18n.text("ui.cancel")};
            if (JOptionPane.showOptionDialog(this, I18n.text("bookmarks.confirm"),
                    I18n.text("bookmarks.manage"), JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE, null, choices, choices[1]) == 0) {
                clearAll.run();
            }
        });
        showBookmarks(bookmarks, remove);
    }

    public void showBookmarks(List<Bookmark> bookmarks, LongConsumer remove) {
        rows.removeAll();
        for (List<Bookmark> members : Bookmark.byWork(bookmarks)) {
            Bookmark first = members.getFirst();
            JLabel group = new JLabel();
            group.putClientProperty("html.disable", true);
            group.setText(first.getWorkTitle());
            group.setToolTipText(first.getWorkPath());
            group.setBorder(BorderFactory.createEmptyBorder(8, 4, 2, 0));
            group.setAlignmentX(LEFT_ALIGNMENT);
            rows.add(group);
            members.forEach(bookmark -> addEntry(bookmark, remove));
        }
        if (bookmarks.isEmpty()) {
            rows.add(new JLabel(I18n.text("bookmarks.empty")));
        }
        clear.setEnabled(!bookmarks.isEmpty());
        revalidate();
        repaint();
    }

    private void addEntry(Bookmark bookmark, LongConsumer remove) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setAlignmentX(LEFT_ALIGNMENT);
        JLabel label = new JLabel();
        label.putClientProperty("html.disable", true);
        label.setText(bookmark.getName());
        row.add(label);
        JButton delete = new JButton(I18n.text("bookmarks.delete"));
        delete.addActionListener(_ -> remove.accept(bookmark.getId()));
        row.add(delete, BorderLayout.EAST);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        rows.add(row);
    }
}
