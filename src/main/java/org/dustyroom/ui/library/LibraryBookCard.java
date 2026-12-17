package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.components.BookCard;
import org.dustyroom.ui.components.ReaderIconKind;

import javax.swing.*;
import java.util.Set;
import java.util.function.Consumer;

final class LibraryBookCard extends BookCard {
    private final JButton chapters = new JButton();
    private final JButton read = new JButton();
    private LibraryChapter resume;

    LibraryBookCard(LibraryWork work, Set<String> available, Runnable details, Consumer<LibraryChapter> open,
                    Runnable edit, Runnable remove) {
        super(work.getRoot(), details);
        chapters.putClientProperty("JButton.buttonType", "borderless");
        chapters.addActionListener(_ -> details.run());
        read.addActionListener(_ -> open.accept(resume));
        Box actions = Box.createHorizontalBox();
        actions.add(read);
        actions.add(iconButton(ReaderIconKind.EDIT, I18n.text("library.edit"), edit));
        actions.add(iconButton(ReaderIconKind.TRASH, I18n.text("ui.remove_from_library"), remove));
        setFooter(chapters, actions);
        update(work, available);
    }

    void update(LibraryWork work, Set<String> available) {
        resume = work.getResumeChapter();
        setHeading(work.getTitle(), resume.getSource().getTitle(), true, I18n.text("library.viewChapters", work.getTitle()));
        if (resume.isFinished()) {
            setProgress(resume.getProgress(), 1, 1);
        } else {
            setProgress(resume.getProgress(), resume.getPage(), resume.getPageCount());
        }
        setAvailability(LibrarySnapshot.hasMissingChapters(work, available) ? I18n.text("ui.some_sources_are_unavailable") : "");

        chapters.setText(I18n.text("library.chapterCount", work.getChapters().size(), work.getCompleted()));
        chapters.setToolTipText(chapters.getText());
        read.setText(resume.getLastRead() > 0 ? I18n.text("ui.continue_reading") : I18n.text("ui.start_reading"));
        read.setEnabled(available.contains(resume.getId()));
    }
}
