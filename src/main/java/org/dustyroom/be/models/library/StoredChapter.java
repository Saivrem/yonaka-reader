package org.dustyroom.be.models.library;

import lombok.Value;

/** One chapter and its owner at the start of a scan. A stamp belongs to that owner only. */
@Value
public class StoredChapter {
    String path;
    String root;
    String markerId;
    String stamp;
}
