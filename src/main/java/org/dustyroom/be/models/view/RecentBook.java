package org.dustyroom.be.models.view;

import lombok.Value;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.utils.FileUtils;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;

/** Snapshot shared by the welcome view and Open Recent menu. */
@Value
public class RecentBook {
    List<BookState> chapters;
    Map<ReadingTarget, ChapterOwner> owners;
    boolean sharedPath;
    boolean available;
    BufferedImage cover;

    public RecentBook(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners, boolean sharedPath,
                      boolean available, BufferedImage cover) {
        this.chapters = List.copyOf(chapters);
        this.owners = Map.copyOf(owners);
        this.sharedPath = sharedPath;
        this.available = available;
        this.cover = cover;
    }

    public BookState getState() {
        return chapters.getFirst();
    }

    public BookSelection getSelection() {
        return selection(getState());
    }

    public BookSelection selection(BookState chapter) {
        return BookSelection.from(chapter, owners);
    }

    /** Older chapters are checked on demand, so loading Home never probes an entire series. */
    public boolean canSelect(BookState chapter) {
        return available || !chapter.equals(getState());
    }

    public String getTitle() {
        ReadingTarget target = getState().getTarget();
        String title = baseTitle(target);
        if (sharedPath) {
            String context = target.getChapterId() == null ? "ui.file" : "ui.library";
            title += " (" + I18n.text(context) + ")";
        }
        return title;
    }

    public String getDetail() {
        ReadingTarget target = getState().getTarget();
        File source = new File(target.getSourceId());
        if (target.getChapterId() != null || target.getOpeningRoot() != null || FileUtils.isSupportedArchive(source.getName())) {
            return chapterTitle(getState());
        }
        File parent = source.getParentFile();
        return parent == null ? "" : parent.getName();
    }

    /** A single recently read chapter has no submenu in which to show its volume. */
    public String getEntryTitle() {
        String title = getTitle();
        if (chapters.size() > 1) {
            return I18n.text("recent.menuGroup", title, chapters.size());
        }
        String chapter = chapterTitle(getState());
        return title.equals(chapter) ? title : title + " — " + chapter;
    }

    private String baseTitle(ReadingTarget target) {
        File file = new File(target.getSourceId());
        if (target.getChapterId() == null && target.getOpeningRoot() == null && FileUtils.isSupportedArchive(file.getName())) {
            File parent = file.getParentFile();
            if (parent != null && !parent.getName().isBlank()) {
                return parent.getName();
            }
        }
        ChapterOwner owner = owners.get(target);
        if (owner != null) {
            return owner.getTitle();
        }
        if (target.getOpeningRoot() != null) {
            file = new File(target.getOpeningRoot());
        }
        String name = file.getName();
        return name.isBlank() ? file.getPath() : name;
    }

    public String chapterTitle(BookState chapter) {
        ChapterOwner owner = owners.get(chapter.getTarget());
        return owner == null ? new File(chapter.getTarget().getSourceId()).getName() : owner.getChapter();
    }

    public List<BookState> menuChapters() {
        return chapters.subList(0, Math.min(chapters.size(), 20));
    }

    public String getProgress() {
        return I18n.text("reading.progress", getState().getPageNumber(), getState().getPageCount());
    }
}
