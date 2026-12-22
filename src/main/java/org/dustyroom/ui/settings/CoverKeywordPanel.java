package org.dustyroom.ui.settings;

import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.ui.i18n.UiText;

import javax.swing.*;
import java.awt.*;
import java.util.Collections;
import java.util.List;

final class CoverKeywordPanel extends JPanel {
    private final DefaultListModel<String> words = new DefaultListModel<>();
    private final JList<String> keywords = new JList<>(words);
    private final JTextField entry = new JTextField();
    private final JButton remove = button("−", "settings.removeCoverKeyword");
    private final JButton raise = button("↑", "settings.raiseCoverKeyword");
    private final JButton lower = button("↓", "settings.lowerCoverKeyword");

    CoverKeywordPanel() {
        super(new BorderLayout(0, 6));
        JLabel label = UiText.label("settings.coverKeywords");
        label.setLabelFor(keywords);
        JButton restore = UiText.button("ui.restore_defaults");
        UiText.accessible(restore, "settings.restoreCoverKeywords");
        UiText.tooltip(restore, "settings.restoreCoverKeywords");
        restore.addActionListener(_ -> setCoverKeywords(CoverKeywords.DEFAULTS));
        JPanel heading = new JPanel(new BorderLayout(8, 0));
        heading.add(label, BorderLayout.LINE_START);
        heading.add(restore, BorderLayout.LINE_END);
        add(heading, BorderLayout.NORTH);

        keywords.setVisibleRowCount(4);
        keywords.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiText.accessible(keywords, "settings.coverKeywords");
        UiText.tooltip(keywords, "settings.coverKeywordsHint");
        keywords.addListSelectionListener(_ -> updateButtons());
        add(new JScrollPane(keywords), BorderLayout.CENTER);
        add(controls(), BorderLayout.SOUTH);
    }

    private JPanel controls() {
        JLabel label = UiText.label("settings.newCoverKeyword");
        label.setLabelFor(entry);
        UiText.accessible(entry, "settings.newCoverKeyword");
        UiText.tooltip(entry, "settings.addCoverKeyword");
        entry.addActionListener(_ -> addKeyword());
        JButton add = button("+", "settings.addCoverKeyword");
        add.addActionListener(_ -> addKeyword());
        remove.addActionListener(_ -> {
            int index = keywords.getSelectedIndex();
            words.remove(index);
            select(Math.min(index, words.size() - 1));
        });
        raise.addActionListener(_ -> move(-1));
        lower.addActionListener(_ -> move(1));
        JPanel buttons = new JPanel(new GridLayout(1, 4, 4, 0));
        buttons.add(add);
        buttons.add(remove);
        buttons.add(raise);
        buttons.add(lower);
        JPanel controls = new JPanel(new BorderLayout(8, 6));
        controls.add(label, BorderLayout.LINE_START);
        controls.add(entry, BorderLayout.CENTER);
        controls.add(buttons, BorderLayout.LINE_END);
        controls.add(UiText.label("settings.coverKeywordsHint"), BorderLayout.SOUTH);
        return controls;
    }

    private static JButton button(String symbol, String key) {
        JButton button = new JButton(symbol);
        UiText.accessible(button, key);
        UiText.tooltip(button, key);
        return button;
    }

    void setCoverKeywords(CoverKeywords value) {
        entry.setText("");
        words.clear();
        words.addAll(value.getValues());
        select(words.isEmpty() ? -1 : 0);
    }

    CoverKeywords getCoverKeywords() {
        return new CoverKeywords(Collections.list(words.elements()));
    }

    private void addKeyword() {
        List<String> proposed = Collections.list(words.elements());
        proposed.add(entry.getText());
        CoverKeywords updated = new CoverKeywords(proposed);
        if (updated.getValues().size() > words.size()) {
            words.addElement(updated.getValues().getLast());
            select(words.size() - 1);
        }
        entry.setText("");
        entry.requestFocusInWindow();
    }

    private void move(int step) {
        int index = keywords.getSelectedIndex();
        int target = index + step;
        words.add(target, words.remove(index));
        select(target);
    }

    private void select(int index) {
        if (index >= 0) {
            keywords.setSelectedIndex(index);
            keywords.ensureIndexIsVisible(index);
        }
        updateButtons();
    }

    private void updateButtons() {
        int index = keywords.getSelectedIndex();
        remove.setEnabled(index >= 0);
        raise.setEnabled(index > 0);
        lower.setEnabled(index >= 0 && index < words.size() - 1);
    }
}
