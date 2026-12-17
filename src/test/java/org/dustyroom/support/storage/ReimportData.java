package org.dustyroom.support.storage;

import lombok.Getter;

@Getter
final class ReimportData {
    private String extra;
    private String renamed;
    private String[] extraPages;
    private String[] reordered;
    private String[] lostBookmark;
    private String[] lostPosition;
    private String bookmark;
    private String destination;
}
