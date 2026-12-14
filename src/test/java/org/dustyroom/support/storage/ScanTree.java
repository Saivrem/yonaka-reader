package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.Map;

@Getter
final class ScanTree {
    private String root;
    private String page;
    private Map<String, String> archives;
    private Map<String, String> files;
}
