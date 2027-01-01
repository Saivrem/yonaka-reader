package org.dustyroom.be.models.view;

import lombok.Value;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.FileUtils;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Snapshot shared by the welcome view and Open Recent menu. */
@Value
public class RecentBook {
    List<BookState> chapters;
    Map<ReadingTarget, ChapterOwner> owners;
    boolean sharedPath;
    boolean mixedOpenings;
    boolean available;
    String thumbnailId;
    BufferedImage cover;
    boolean coverPending;

    /** Publish fresh positions and availability immediately, including a known cover when possible. */
    public static RecentBook forRefresh(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners,
                                        boolean sharedPath, boolean available, String thumbnailId, BufferedImage cached) {
        boolean pending = thumbnailId != null && cached == null;
        return new RecentBook(chapters, owners, sharedPath, available, thumbnailId, cached, pending);
    }

    public RecentBook(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners, boolean sharedPath,
                      boolean available, BufferedImage cover) {
        this(chapters, owners, sharedPath, available, null, cover, false);
    }

    private RecentBook(List<BookState> chapters, Map<ReadingTarget, ChapterOwner> owners, boolean sharedPath,
                       boolean available, String thumbnailId, BufferedImage cover, boolean coverPending) {
        this.chapters = List.copyOf(chapters);
        this.owners = Map.copyOf(owners);
        this.sharedPath = sharedPath;
        String context = contextKey(getState().getTarget());
        this.mixedOpenings = this.chapters
                .stream()
                .anyMatch(chapter -> !context.equals(contextKey(chapter.getTarget())));
        this.available = available;
        this.thumbnailId = thumbnailId;
        this.cover = cover;
        this.coverPending = coverPending;
    }

    /** A completed lookup with no image clears any previously displayed cover. */
    public RecentBook withCover(BufferedImage image, boolean available) {
        return new RecentBook(chapters, owners, sharedPath, available, thumbnailId, image, false);
    }

    /** Group by the saved folder spelling, even on a case-insensitive filesystem or an offline drive. */
    public static String folderOf(BookState state, ChapterOwner owner) {
        ReadingTarget target = state.getTarget();
        if (target.getOpeningRoot() != null) {
            return target.getOpeningRoot();
        }
        String source = target.getSourceId();
        if (owner != null && owner.getWorkRoot() != null && !source.equals(owner.getWorkRoot())) {
            return owner.getWorkRoot();
        }

        // Loose pages use the folder itself as their source. Standalone documents use the file.
        if (state.getPageId() != null && source.equals(new File(state.getPageId()).getParent())) {
            return source;
        }
        return LibraryPaths.localPath(source)
                           .map(Path::getParent)
                           .map(Path::toString)
                           .orElse(source);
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
        ChapterOwner owner = owners.get(target);
        if (chapters.size() > 1 && (mixedOpenings || !singleWork(owner))) {
            return displayName(new File(folderOf(getState(), owner)));
        }
        return baseTitle(target);
    }

    public String getSourceLabel() {
        return I18n.text(getState().getTarget().getChapterId() == null ? "recent.openedDirectly" : "recent.fromLibrary");
    }

    public String getTitleWithSource() {
        return getTitle() + " · " + getSourceLabel();
    }

    private boolean singleWork(ChapterOwner owner) {
        return owner != null && owner.getWorkId() != null && owners.values()
                .stream()
                .allMatch(other -> owner.getWorkId().equals(other.getWorkId()));
    }

    public String getDetail() {
        ReadingTarget target = getState().getTarget();
        String detail = detailName(target);
        if (mixedOpenings || sharedPath) {
            String method = I18n.text(contextKey(target));
            return detail.isBlank() ? method : method + " · " + detail;
        }
        return detail;
    }

    private String detailName(ReadingTarget target) {
        File source = new File(SourceAddress.path(target.getSourceId()));
        if (chapters.size() > 1 || target.getChapterId() != null || target.getOpeningRoot() != null
                || FileUtils.isSupportedArchive(source.getName())) {
            return chapterTitle(getState());
        }
        File parent = source.getParentFile();
        return parent == null ? "" : parent.getName();
    }

    /** A single recently read chapter has no submenu in which to show its volume. */
    public String getEntryTitle() {
        String title = getTitleWithSource();
        if (chapters.size() > 1) {
            return I18n.text("recent.menuGroup", title, chapters.size());
        }
        if (sharedPath) {
            title += " (" + I18n.text(contextKey(getState().getTarget())) + ")";
        }
        String chapter = chapterTitle(getState());
        return getTitle().equals(chapter) ? title : title + " — " + chapter;
    }

    private String baseTitle(ReadingTarget target) {
        File file = new File(SourceAddress.path(target.getSourceId()));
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
        return displayName(file);
    }

    private static String displayName(File file) {
        String name = file.getName();
        return name.isBlank() ? file.getPath() : name;
    }

    public String chapterTitle(BookState chapter) {
        ReadingTarget target = chapter.getTarget();
        ChapterOwner owner = owners.get(target);
        File source = new File(SourceAddress.path(target.getSourceId()));
        String name = owner == null ? SourceAddress.name(target.getSourceId()) : owner.getChapter();
        if (target.getOpeningRoot() != null) {
            if (SourceAddress.entry(target.getSourceId()) != null && !target.getOpeningRoot().equals(source.getPath())) {
                name = source.getName() + "/" + name;
            }
            File parent = source.getParentFile();
            if (parent != null && target.getOpeningRoot().equals(parent.getParent())) {
                name = parent.getName() + "/" + name;
            }
        }
        return name;
    }

    private static String contextKey(ReadingTarget target) {
        if (target.getChapterId() != null) {
            return "ui.library";
        }
        String root = target.getOpeningRoot();
        String source = target.getSourceId();
        boolean container = SourceAddress.entry(source) != null && SourceAddress.path(source).equals(root);
        return root == null || container ? "ui.file" : "recent.folder";
    }

    public String chapterProgress(BookState chapter) {
        String context = I18n.text(contextKey(chapter.getTarget()));
        return context + " · " + chapter.getPageNumber() + "/" + chapter.getPageCount() + " · " + chapterTitle(chapter);
    }

    public static String chapterHint(String progress, BookState chapter) {
        return progress + "\n" + SourceAddress.display(chapter.getTarget().getSourceId());
    }

    public List<BookState> menuChapters() {
        return chapters.subList(0, Math.min(chapters.size(), 20));
    }

    public String getProgress() {
        return I18n.text("reading.progress", getState().getPageNumber(), getState().getPageCount());
    }
}
