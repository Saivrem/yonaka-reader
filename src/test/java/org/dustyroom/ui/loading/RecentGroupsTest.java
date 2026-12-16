package org.dustyroom.ui.loading;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.ui.support.session.RecentGroupCase;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

class RecentGroupsTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("org.dustyroom.ui.support.session.RecentGroupCase#cases")
    void selectsChaptersInReadingOrder(RecentGroupCase example) {
        List<List<BookState>> cards = RecentGroups.select(example.books(), example.isGrouped(), example.owners());

        example.expectGroups(cards);
    }
}
