package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

@Getter
final class RecentData {
    private String missing;
    private String broken;
    private String progress;
    private BookState position;
}
