package org.dustyroom.ui.support.thumbnails;

import lombok.Value;

import java.awt.image.BufferedImage;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@Value
class ThumbnailRequest {
    int index;
    BooleanSupplier wanted;
    Consumer<BufferedImage> reply;
}
