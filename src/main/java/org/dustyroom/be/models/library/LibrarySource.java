package org.dustyroom.be.models.library;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

@Getter
@EqualsAndHashCode
@Setter
@Accessors(chain = true)
public final class LibrarySource {
    private String path;
    private String title;
    private boolean directory;

    /** Optional verification result from the scanner. Source identity is independent of the cache. */
    @EqualsAndHashCode.Exclude
    private String stamp;

    @Builder
    public LibrarySource(String path, String title, boolean directory) {
        this.path = path;
        this.title = title;
        this.directory = directory;
    }
}
