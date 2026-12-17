package org.dustyroom.be.models.view;

import lombok.Value;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentSelection;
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

    public RecentSelection getSelection() {
        return selection(getState());
    }

    public RecentSelection selection(BookState chapter) {
        return RecentSelection.from(chapter, owners);
    }

    /** Older chapters are checked on demand, so loading Home never probes an entire series. */
    public boolean canSelect(BookState chapter) {
        return available || !chapter.equals(getState());
    }

    public String getTitle() {
        BookState state = getState();
        String title = baseTitle(state);
        if (sharedPath) {
            String context = state.getChapterId() == null ? "ui.file" : "ui.library";
            title += " (" + I18n.text(context) + ")";
        }
        return title;
    }

    public String getDetail() {
        BookState state = getState();
        File source = new File(state.getSourceId());
        if (state.getChapterId() != null || state.getOpeningRoot() != null || FileUtils.isSupportedArchive(source.getName())) {
            return chapterTitle(state);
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

    private String baseTitle(BookState state) {
        File file = new File(state.getSourceId());
        if (state.getChapterId() == null && state.getOpeningRoot() == null && FileUtils.isSupportedArchive(file.getName())) {
            File parent = file.getParentFile();
            if (parent != null && !parent.getName().isBlank()) {
                return parent.getName();
            }
        }
        ChapterOwner owner = owners.get(state.getTarget());
        if (owner != null) {
            return owner.getTitle();
        }
        if (state.getOpeningRoot() != null) {
            file = new File(state.getOpeningRoot());
        }
        String name = file.getName();
        return name.isBlank() ? file.getPath() : name;
    }

    public String chapterTitle(BookState chapter) {
        ChapterOwner owner = owners.get(chapter.getTarget());
        return owner == null ? new File(chapter.getSourceId()).getName() : owner.getChapter();
    }

    public List<BookState> menuChapters() {
        return chapters.subList(0, Math.min(chapters.size(), 20));
    }

    public String getProgress() {
        return I18n.text("reading.progress", getState().getPageNumber(), getState().getPageCount());
    }
}
