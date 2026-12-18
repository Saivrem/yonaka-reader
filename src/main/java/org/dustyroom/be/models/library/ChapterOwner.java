package org.dustyroom.be.models.library;

import lombok.Value;
import lombok.With;

/** Labels and identity for a shelf chapter or a direct reading context in Recent. */
@Value
public class ChapterOwner {
    String workId;
    String markerId;
    @With String title;
    @With String chapter;
    String workRoot;
}
