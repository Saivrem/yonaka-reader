package org.dustyroom.ui.support.session;

import lombok.Getter;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.support.storage.SpreadSnapshot;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;

@Getter
final class SessionData {
    private Map<String, List<String>> books;
    private Dimension portrait;
    private Map<String, Dimension> pageSizes;
    private Map<String, List<Rectangle>> animations;
    private Map<String, BookState> positions;
    private Map<String, SpreadSnapshot> spreads;
    private Map<String, List<Integer>> decodes;
    private Map<String, List<String>> callbacks;
    private Map<String, List<String>> messages;
    private Map<String, String> titles;
    private List<String> volumes;
    private List<String> pages;
    private String thumbnailId;
    private String replacementThumbnailId;
}
