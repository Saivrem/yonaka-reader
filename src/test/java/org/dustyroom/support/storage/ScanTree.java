package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.Map;

@Getter
final class ScanTree {
    private Map<String, String> archives;
    private Map<String, String> files;
}
