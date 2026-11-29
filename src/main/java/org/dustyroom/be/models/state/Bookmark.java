package org.dustyroom.be.models.state;

public record Bookmark(long id, String name, String workPath, String workTitle, BookState state) {
}
