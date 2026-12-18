package org.dustyroom.ui.loading;

import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.ui.support.session.RecentGroupCase;
import org.dustyroom.ui.support.session.RecentLabels;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

class RecentGroupsTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.ui.support.session.RecentGroupCase#cases")
    void selectsChaptersInReadingOrder(RecentGroupCase example) {
        List<List<BookState>> cards = RecentGroups.select(example.recent(), example.isGrouped());

        example.expectGroups(cards);
    }

    @ParameterizedTest(name = "Same title and overlapping work IDs, grouped = {0}")
    @ValueSource(booleans = {true, false})
    void onlyAmbiguousEntriesShowTheDistinguishingPartOfTheWorkId(boolean grouped) {
        RecentLabels example = RecentLabels.load();
        RecentHistory history = example.getHistory();
        List<List<BookState>> groups = RecentGroups.select(history, grouped);

        Map<ReadingTarget, ChapterOwner> labels = RecentGroups.labels(history, groups, grouped);

        example.expectLabels(labels, grouped);
    }
}
