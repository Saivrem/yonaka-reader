package org.dustyroom.ui.support.session;

import lombok.Getter;

import java.awt.Dimension;
import java.util.List;
import java.util.Map;

@Getter
final class CacheCase {
    private String name;
    private String sharedPageId;
    private int capacity;
    private long limit;
    private Map<String, Dimension> images;
    private List<String> initial = List.of();
    private List<String> retained;
    private long bytes;
}
