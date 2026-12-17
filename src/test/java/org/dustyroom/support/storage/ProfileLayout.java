package org.dustyroom.support.storage;

import lombok.Getter;

import java.util.List;

@Getter
final class ProfileLayout {
    private List<String> coexisting;
    private List<String> moved;
    private String sharedId;
    private List<String> existing;
    private List<String> rolledBack;
    private List<String> missing;
}
