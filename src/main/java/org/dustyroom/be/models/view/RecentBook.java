package org.dustyroom.be.models.view;

import lombok.Builder;
import lombok.Value;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot shared by the welcome view and Open Recent menu.
 */
@Value
public class RecentBook {
    BookState state;
    boolean available;
    BufferedImage cover;
    List<BookState> chapters;
    Map<String, ChapterOwner> owners;

    public RecentBook(BookState state, boolean available, BufferedImage cover, List<BookState> chapters,
                      Map<String, ChapterOwner> owners) {
        this.state = state;
        this.available = available;
        this.cover = cover;
        this.chapters = List.copyOf(chapters);
        this.owners = Map.copyOf(owners);
    }

    @Builder
    public RecentBook(BookState state, boolean available, BufferedImage cover, List<BookState> chapters) {
        this(state, available, cover, chapters, Map.of());
    }

    public RecentBook(BookState state, boolean available, BufferedImage cover) {
        this(state, available, cover, List.of(state));
    }

    public String getTitle() {
        ChapterOwner owner = owners.get(state.getSourceId());
        if (owner != null) {
            return owner.getTitle();
        }
        File file = new File(state.getSourceId());
        File parent = file.getParentFile();
        if (chapters.size() > 1 && parent != null) {
            file = parent;
        }

        String name = file.getName();
        return name.isBlank() ? state.getSourceId() : name;
    }

    public String chapterTitle(BookState chapter) {
        String source = chapter.getSourceId();
        ChapterOwner owner = owners.get(source);
        return owner == null ? new File(source).getName() : owner.getChapter();
    }

    /** A single recently read chapter has no submenu in which to show its volume. */
    public String getEntryTitle() {
        String title = getTitle();
        if (chapters.size() == 1 && !owners.isEmpty()) {
            String chapter = chapterTitle(state);
            if (!title.equals(chapter)) {
                return title + " — " + chapter;
            }
        }
        return title;
    }

    public List<BookState> menuChapters() {
        return chapters.subList(0, Math.min(chapters.size(), 20));
    }

    public String getProgress() {
        return I18n.text("reading.progress", state.getPageNumber(), state.getPageCount());
    }
}
