package org.dustyroom.be.models.view;

import lombok.Value;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;

/** Snapshot shared by the welcome view and Open Recent menu. */
@Value
public class RecentBook {
    BookState state;
    boolean available;
    BufferedImage cover;
    List<BookState> chapters;
    Map<ReadingTarget, ChapterOwner> owners;
    boolean alsoDirect;

    public RecentBook(BookState state, boolean available, BufferedImage cover, List<BookState> chapters,
                      Map<ReadingTarget, ChapterOwner> owners, boolean alsoDirect) {
        this.state = state;
        this.available = available;
        this.cover = cover;
        this.chapters = List.copyOf(chapters);
        this.owners = Map.copyOf(owners);
        this.alsoDirect = alsoDirect;
    }

    public RecentBook(BookState state, boolean available, BufferedImage cover, List<BookState> chapters) {
        this(state, available, cover, chapters, Map.of(), false);
    }

    public RecentBook(BookState state, boolean available, BufferedImage cover) {
        this(state, available, cover, List.of(state));
    }

    public String getTitle() {
        return formatTitle(false);
    }

    /** A single recently read chapter has no submenu in which to show its volume. */
    public String getEntryTitle() {
        return formatTitle(chapters.size() == 1);
    }

    private String formatTitle(boolean includeChapter) {
        String title = baseTitle();
        String label = alsoDirect ? title + " (" + I18n.text("ui.library") + ")" : title;
        if (includeChapter) {
            String chapter = chapterTitle(state);
            if (!title.equals(chapter)) {
                return label + " — " + chapter;
            }
        }
        return label;
    }

    private String baseTitle() {
        ChapterOwner owner = owners.get(state.getTarget());
        if (owner != null && (chapters.size() == 1 || state.getChapterId() != null || state.getOpeningRoot() != null)) {
            return owner.getTitle();
        }
        File file = new File(state.getSourceId());
        if (state.getOpeningRoot() != null) {
            file = new File(state.getOpeningRoot());
        } else if (chapters.size() > 1 && file.getParentFile() != null) {
            file = file.getParentFile();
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
        return I18n.text("reading.progress", state.getPageNumber(), state.getPageCount());
    }
}
