package org.dustyroom.support.books;

import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
final class SourceFiles {
    private String source;
    private Map<String, String[]> pdfs = Map.of();
    private Map<String, String[]> folders = Map.of();
    private Map<String, String> images = Map.of();
    private Map<String, Map<String, String>> archives = Map.of();
    private List<String> damaged = List.of();
}
