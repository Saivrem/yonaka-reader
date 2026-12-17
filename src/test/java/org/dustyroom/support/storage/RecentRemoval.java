package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.List;

@Getter
public final class RecentRemoval {
    private String name;
    private List<String> removed;
    private List<String> recent;
    private List<String> retained;
}
