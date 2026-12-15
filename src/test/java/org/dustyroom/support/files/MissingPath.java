package org.dustyroom.support.files;

import lombok.Getter;

public final class MissingPath {
    private String name;
    @Getter
    private String path;

    @Override
    public String toString() {
        return name;
    }
}
