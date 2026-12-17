package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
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
    private List<List<String>> expected;

    public static Stream<Named<RecentGroupCase>> cases() {
        return Arrays.stream(json("/session/groups.json", RecentGroupCase[].class))
                     .map(example -> Named.of(example.getName(), example));
    }

    public RecentHistory recent() {
        Map<ReadingTarget, ChapterOwner> labels = owners.entrySet()
                .stream()
                .collect(Collectors.toMap(entry -> target(entry.getKey()), Map.Entry::getValue));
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
        BookState position = json("/session/recent.json", RecentData.class).getPosition();
        return chapters
                .stream()
                .map(this::target)
                .map(target -> new BookState(target.getSourceId(), position.getPageId(), position.getPageNumber(),
                        position.getPageCount(), position.isTwoPageMode(), position.getReadingMode())
                        .setShiftedPairing(position.isShiftedPairing())
                        .setChapterId(target.getChapterId())
                        .setOpeningRoot(target.getOpeningRoot()))
                .toList();
    }

    private ReadingTarget target(String path) {
        ChapterOwner owner = owners.get(path);
        String chapterId = owner != null && owner.getWorkId() != null ? path : null;
        return new ReadingTarget(new File(path).getPath(), chapterId, roots.get(path));
    }
}
