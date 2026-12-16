package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
final class ScanTree {
    private String root;
    private String page;
    private Map<String, String> archives;
    private Map<String, String> files;
    private Map<String, String> links = Map.of();
    private List<String> images;
    private List<String> pdfs;
}
