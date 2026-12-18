package org.dustyroom.be.models.library;

import lombok.Value;

/** Labels and identity for a shelf chapter or a direct reading context in Recent. */
@Value
public class ChapterOwner {
    String workId;
    String markerId;
    String title;
    String chapter;
    String workRoot;
}
