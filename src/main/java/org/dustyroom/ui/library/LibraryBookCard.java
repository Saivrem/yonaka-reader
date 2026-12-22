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

    LibraryBookCard(LibraryWork work, Set<String> available, boolean checking, Runnable activate, Consumer<LibraryChapter> open,
                    Runnable edit, Runnable remove) {
        super(work.getRoot(), activate);
        chapters.putClientProperty("JButton.buttonType", "borderless");
        chapters.addActionListener(_ -> activate.run());
        read.addActionListener(_ -> open.accept(resume));
        Box actions = Box.createHorizontalBox();
        actions.add(read);
        actions.add(iconButton(ReaderIconKind.EDIT, I18n.text("library.edit"), edit));
        actions.add(iconButton(ReaderIconKind.TRASH, I18n.text("ui.remove_from_library"), remove));
        setFooter(chapters, actions);
        update(work, available, checking);
    }

    void update(LibraryWork work, Set<String> available, boolean checking) {
        resume = work.getResumeChapter();
        boolean readable = canRead(work, available);
        setEnabled(readable || work.isBroken());
        String subtitle = resume.getSource().getTitle();
        String description = I18n.text("library.viewChapters", work.getTitle());
        String hint = null;
        if (work.isBroken()) {
            subtitle = I18n.text("library.reimportRequired");
            description = I18n.text("library.reimportTitle", work.getTitle());
            hint = I18n.text("scan.changed");
        } else if (!readable) {
            subtitle = I18n.text(checking ? "ui.checking_library" : "library.unavailable");
            description = work.getTitle() + " — " + subtitle;
            hint = checking ? subtitle : I18n.text("library.unavailableHint");
        }
        setHeading(work.getTitle(), subtitle, isEnabled(), description);
        setDetailsEnabled(readable, hint);
        if (resume.isFinished()) {
            setProgress(resume.getProgress(), 1, 1);
        } else {
            setProgress(resume.getProgress(), resume.getPage(), resume.getPageCount());
        }
        boolean partial = readable && LibrarySnapshot.hasMissingChapters(work, available);
        setAvailability(partial ? I18n.text("ui.some_sources_are_unavailable") : "");

        chapters.setText(work.isBroken() ? I18n.text("library.reimport")
                : I18n.text("library.chapterCount", work.getChapters().size(), work.getCompleted()));
        chapters.setToolTipText(hint == null ? chapters.getText() : hint);
        chapters.setEnabled(isEnabled());
        read.setVisible(!work.isBroken());
        read.setText(resume.getLastRead() > 0 ? I18n.text("ui.continue_reading") : I18n.text("ui.start_reading"));
        read.setEnabled(readable && available.contains(resume.getId()));
    }

    static boolean canRead(LibraryWork work, Set<String> available) {
        return !work.isBroken() && work.getChapters()
                .stream()
                .anyMatch(chapter -> available.contains(chapter.getId()));
    }
}
