package org.dustyroom.support.books;

import lombok.Getter;

import java.util.List;

@Getter
public final class VolumeCase {
    private String name;
    private boolean archives;
    private String source;
    private List<String> volumes;
    private String[] pages;
    private List<PageMetadata> expected;

    @Override
    public String toString() {
        return name;
    }
}
