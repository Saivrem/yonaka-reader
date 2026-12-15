package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;
import org.junit.jupiter.api.Named;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public final class RecentGroupCase {
    @Getter
    private String name;
    @Getter
    private boolean grouped;
    private List<String> history;
    private List<List<String>> expected;

    public static Stream<Named<RecentGroupCase>> cases() {
        return Arrays.stream(json("/session/groups.json", RecentGroupCase[].class))
                     .map(example -> Named.of(example.getName(), example));
    }

    public List<BookState> books() {
        return chapterList(history);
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
                .map(path -> new BookState(Path.of(path).toString(), position.getPageId(), position.getPageNumber(),
                        position.getPageCount(), position.isTwoPageMode(), position.getReadingMode())
                        .setShiftedPairing(position.isShiftedPairing()))
                .toList();
    }
}
