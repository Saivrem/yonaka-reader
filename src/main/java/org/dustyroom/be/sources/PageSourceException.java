package org.dustyroom.be.sources;

import lombok.Getter;

import java.io.File;

@Getter
public class PageSourceException extends RuntimeException {
    private final File source;

    public PageSourceException(String message, File source) {
        super(message);
        this.source = source;
    }

    public PageSourceException(String message, File source, Throwable cause) {
        super(message, cause);
        this.source = source;
    }

}
