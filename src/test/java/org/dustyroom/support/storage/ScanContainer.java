package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.List;

@Getter
public final class ScanContainer {
    private String name;
    private String path;
    private String[] entries;
    private List<String> chapters;
}
