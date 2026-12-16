package org.dustyroom.be.models.library;

import lombok.Value;

/** The library identity and labels for a recently read chapter of a multi-folder work. */
@Value
public class ChapterOwner {
    String id;
    String title;
    String chapter;
}
