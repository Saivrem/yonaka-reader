package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ThumbnailRenderer;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.utils.Constants;
import org.dustyroom.ui.components.BookCoverIcon;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.ui.loading.AsyncViewerSession;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.function.Supplier;

final class LibraryEditor extends JDialog {
    private final AsyncViewerSession session;
    private final LibraryWork work;
    private final Runnable saved;
    private final JTextField title = new JTextField(26);
    private final JTextArea description = new JTextArea(6, 26);
    private final JLabel preview = new JLabel();
    private final JButton choose = UiText.button("library.chooseCover");
    private final JButton reset = UiText.button("library.firstPage");
    private final JButton cancel = UiText.button("ui.cancel");
    private final JButton save = UiText.button("library.save");
    private BufferedImage replacement;

    LibraryEditor(LibraryPanel parent, AsyncViewerSession session, LibraryWork work, Runnable saved) {
        super(SwingUtilities.getWindowAncestor(parent), ModalityType.APPLICATION_MODAL);
        this.session = session;
        this.work = work;
        this.saved = saved;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        UiText.bind(this, "title", dialog -> dialog.setTitle(I18n.text("library.edit")));

        JPanel content = new JPanel(new BorderLayout(16, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));
        content.add(fields(), BorderLayout.CENTER);
        content.add(coverPanel(), BorderLayout.LINE_START);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        cancel.addActionListener(_ -> dispose());
        save.addActionListener(_ -> save());
        actions.add(cancel);
        actions.add(save);
        content.add(actions, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(save);
        getRootPane().registerKeyboardAction(_ -> cancel.doClick(0), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        UiText.bind(this, "size", dialog -> dialog.setMinimumSize(dialog.getPreferredSize()));
        setLocationRelativeTo(parent);
        String id = work.getThumbnailId();
        if (id == null) {
            showCover(null);
        } else {
            enableActions(false);
            session.libraryTask(store -> store.thumbnail(id), this::showCover, this::error);
        }
    }

    private JPanel fields() {
        title.setText(work.getTitle());
        title.setCaretPosition(0);
        UiText.accessible(title, "ui.title");
        description.setText(work.getDescription());
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setCaretPosition(0);
        UiText.accessible(description, "library.description");
        JLabel titleLabel = UiText.label("ui.title");
        titleLabel.setLabelFor(title);
        JLabel descriptionLabel = UiText.label("library.description");
        descriptionLabel.setLabelFor(description);
        JPanel heading = new JPanel(new BorderLayout(0, 6));
        heading.add(titleLabel, BorderLayout.NORTH);
        heading.add(title, BorderLayout.CENTER);
        heading.add(descriptionLabel, BorderLayout.SOUTH);
        JPanel fields = new JPanel(new BorderLayout(0, 6));
        fields.add(heading, BorderLayout.NORTH);
        fields.add(new JScrollPane(description), BorderLayout.CENTER);
        fields.add(UiText.label("library.filesUnchanged"), BorderLayout.SOUTH);
        return fields;
    }

    private JPanel coverPanel() {
        preview.setHorizontalAlignment(SwingConstants.CENTER);
        preview.setPreferredSize(new Dimension(ThumbnailRenderer.LOGICAL_WIDTH, ThumbnailRenderer.LOGICAL_HEIGHT));
        UiText.accessible(preview, "library.cover");
        UiText.tooltip(choose, "library.images");
        choose.addActionListener(_ -> chooseCover());
        reset.addActionListener(_ -> replaceCover(() -> CoverImage.firstPage(work)));
        JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 4));
        buttons.add(choose);
        buttons.add(reset);
        JPanel covers = new JPanel(new BorderLayout(0, 6));
        covers.add(preview, BorderLayout.CENTER);
        covers.add(buttons, BorderLayout.SOUTH);
        return covers;
    }

    private void chooseCover() {
        enableActions(false);
        session.libraryTask(_ -> LibraryInspector.coverDirectory(work), this::showCoverChooser, this::error);
    }

    private void showCoverChooser(File directory) {
        if (!isDisplayable()) {
            return;
        }
        JFileChooser chooser = new JFileChooser(directory);
        chooser.setDialogTitle(I18n.text("library.chooseCover"));
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter(I18n.text("library.images"),
                Constants.IMAGE_FORMATS.toArray(String[]::new)));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && isDisplayable()) {
            File selected = chooser.getSelectedFile();
            replaceCover(() -> CoverImage.fromFile(selected));
        } else {
            enableActions(true);
        }
    }

    private void replaceCover(Supplier<BufferedImage> load) {
        enableActions(false);
        session.libraryTask(_ -> load.get(), image -> {
            if (image == null) {
                error(I18n.text("library.firstPageFailed"));
                return;
            }
            replacement = image;
            showCover(image);
        }, this::error);
    }

    private void showCover(BufferedImage image) {
        if (!isDisplayable()) {
            return;
        }
        preview.setIcon(image == null ? new ReaderIcon(ReaderIconKind.OPEN)
                : new BookCoverIcon(image, preview.getPreferredSize()));
        enableActions(true);
    }

    private void enableActions(boolean enabled) {
        choose.setEnabled(enabled);
        reset.setEnabled(enabled);
        save.setEnabled(enabled);
    }

    private void save() {
        String name = title.getText().strip();
        if (name.isEmpty()) {
            error(I18n.text("errors.a_title_is_required"));
            title.requestFocusInWindow();
            return;
        }
        String text = description.getText();
        BufferedImage image = replacement;
        enableActions(false);
        title.setEditable(false);
        description.setEditable(false);
        cancel.setEnabled(false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        session.libraryWrite(store -> store.updateLibrary(work.getId(), name, text, image), () -> {
            dispose();
            saved.run();
        }, this::error);
    }

    private void error(String message) {
        if (!isDisplayable()) {
            return;
        }
        enableActions(true);
        title.setEditable(true);
        description.setEditable(true);
        cancel.setEnabled(true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JOptionPane.showMessageDialog(this, message, getTitle(), JOptionPane.ERROR_MESSAGE);
    }
}
