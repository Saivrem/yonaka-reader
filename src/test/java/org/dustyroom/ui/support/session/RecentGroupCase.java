package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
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
    private List<List<String>> expected;

    public static Stream<Named<RecentGroupCase>> cases() {
        return Arrays.stream(json("/session/groups.json", RecentGroupCase[].class))
                     .map(example -> Named.of(example.getName(), example));
    }

    public List<BookState> books() {
        return chapterList(history);
    }

    public Map<String, ChapterOwner> owners() {
        return owners.entrySet()
                     .stream()
                     .collect(Collectors.toMap(entry -> new File(entry.getKey()).getPath(), Map.Entry::getValue));
    }

    public void expectGroups(List<List<BookState>> cards) {
        List<List<BookState>> groups = expected
                .stream()
                .map(RecentGroupCase::chapterList)
                .toList();
        assertEquals(groups, cards, name);
    }

    private static List<BookState> chapterList(List<String> chapters) {
        BookState position = json("/session/recent.json", RecentData.class).getPosition();
        return chapters
                .stream()
                .map(path -> new BookState(new File(path).getPath(), position.getPageId(), position.getPageNumber(),
                        position.getPageCount(), position.isTwoPageMode(), position.getReadingMode())
                        .setShiftedPairing(position.isShiftedPairing()))
                .toList();
    }
}
