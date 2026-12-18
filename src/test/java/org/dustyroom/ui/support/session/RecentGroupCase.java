package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.utils.FileUtils;
import org.junit.jupiter.api.Named;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public final class RecentGroupCase {
    @Getter
    private String name;
    @Getter
    private boolean grouped;
    private List<String> history;
    private Map<String, ChapterOwner> owners = Map.of();
    private Map<String, String> roots = Map.of();
    private Map<String, String> imagePages = Map.of();
    private List<List<String>> expected;

    public static Stream<Named<RecentGroupCase>> cases() {
        return Arrays.stream(json("/session/groups.json", RecentGroupCase[].class))
                     .map(example -> Named.of(example.getName(), example));
    }

    public RecentHistory recent() {
        Map<ReadingTarget, ChapterOwner> labels = owners.keySet()
                .stream()
                .collect(Collectors.toMap(this::target, this::owner));
        return new RecentHistory(chapterList(history), labels);
    }

    public void expectGroups(List<List<BookState>> cards) {
        List<List<BookState>> groups = expected
                .stream()
                .map(this::chapterList)
                .toList();
        assertEquals(groups, cards, name);
    }

    private List<BookState> chapterList(List<String> chapters) {
        BookState position = RecentData.load().getPosition();
        return chapters
                .stream()
                .map(path -> chapter(path, position))
                .toList();
    }

    private BookState chapter(String path, BookState position) {
        String image = imagePages.get(path);
        String pageId = position.getPageId();
        if (image != null) {
            pageId = absolute(image);
        } else if (FileUtils.isSupportedPdf(path)) {
            pageId = Integer.toString(position.getPageNumber());
        }

        return new BookState(target(path), pageId, position.getPageNumber(), position.getPageCount(),
                position.isTwoPageMode(), position.getReadingMode()).setShiftedPairing(position.isShiftedPairing());
    }

    private ReadingTarget target(String path) {
        ChapterOwner owner = owners.get(path);
        String chapterId = owner != null && owner.getWorkId() != null ? path : null;
        return new ReadingTarget(absolute(path), chapterId, absolute(roots.get(path)));
    }

    private ChapterOwner owner(String path) {
        ChapterOwner owner = owners.get(path);
        return new ChapterOwner(owner.getWorkId(), owner.getMarkerId(), owner.getTitle(), owner.getChapter(),
                absolute(owner.getWorkRoot()));
    }

    private static String absolute(String path) {
        return path == null ? null : new File(path).getAbsolutePath();
    }
}
