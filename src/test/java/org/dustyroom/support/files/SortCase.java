package org.dustyroom.support.files;

import lombok.Getter;

import java.util.List;

import static org.dustyroom.support.TestResources.json;

@Getter
public final class SortCase {
    private String name;
    private List<String> input;
    private List<String> expected;

    public static SortCase[] examples() {
        return json("/files/sorting.json", SortCase[].class);
    }

    @Override
    public String toString() {
        return name;
    }
}
