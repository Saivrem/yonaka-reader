package org.dustyroom.support.storage;

import lombok.Getter;

@Getter
public final class BookmarkGroupCase {
    private String name;
    private String source;
    private boolean directory;
    private int page;
    private String expected;
    private String label;

    @Override
    public String toString() {
        return name;
    }
}
