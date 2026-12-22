package org.dustyroom.ui.library;

import lombok.Value;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;

@Value
class LibraryCoverRequest {
    long generation;
    String workId;
    String thumbnailId;
    Consumer<BufferedImage> loaded;
}
