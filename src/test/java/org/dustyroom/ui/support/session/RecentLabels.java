package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;

import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public final class RecentLabels {
    @Getter
    private RecentHistory history;
    private List<List<String>> groupedLabels;
    private List<List<String>> separateLabels;

    public static RecentLabels load() {
        return json("/session/recent-labels.json", RecentLabels.class);
    }

    public void expectLabels(Map<ReadingTarget, ChapterOwner> labels, boolean grouped) {
        assertEquals(history.getOwners().keySet(), labels.keySet());
        List<List<String>> actual = history.getBooks()
                .stream()
                .map(BookState::getTarget)
                .map(labels::get)
                .map(owner -> List.of(owner.getTitle(), owner.getChapter()))
                .toList();
        assertEquals(grouped ? groupedLabels : separateLabels, actual);
    }
}
