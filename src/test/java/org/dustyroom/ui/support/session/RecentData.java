package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;

import java.util.List;

@Getter
final class RecentData {
    private String missing;
    private String broken;
    private String progress;
    private String title;
    private String shelfLabel;
    private String directLabel;
    private String customCover;
    private String firstPage;
    private String book;
    private List<String> sources;
    private String read;
    private List<String> pages;
    private BookState chapter;
    private BookState position;
}
