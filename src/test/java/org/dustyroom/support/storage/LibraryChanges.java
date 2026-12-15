package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.List;

@Getter
final class LibraryChanges {
    private String renamed;
    private String overlappingTitle;
    private List<String> overlappingSources;
    private String rejectedSource;
    private long addedAt;
    private long lastRead;
}
