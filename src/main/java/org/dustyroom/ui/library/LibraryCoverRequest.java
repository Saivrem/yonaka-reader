package org.dustyroom.ui.library;

import lombok.Value;
import org.dustyroom.be.models.library.LibraryWork;

import java.awt.image.BufferedImage;
import java.util.function.Consumer;

@Value
class LibraryCoverRequest {
    long generation;
    LibraryWork work;
    Consumer<BufferedImage> loaded;
}
