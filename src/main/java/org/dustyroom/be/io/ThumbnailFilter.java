package org.dustyroom.be.io;

import javax.imageio.ImageReader;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.stream.ImageInputStream;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.image.AreaAveragingScaleFilter;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.FilteredImageSource;
import java.awt.image.ImageConsumer;
import java.awt.image.ImageObserver;
import java.awt.image.PixelGrabber;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.CancellationException;

/** Average scanlines from the encoded image without retaining a full-size raster. */
final class ThumbnailFilter extends AreaAveragingScaleFilter {
    // Toolkit needs the entire encoded input. Bound that cost independently of archive entry sizes.
    private static final int MAX_ENCODED_BYTES = 16 * 1024 * 1024;
    private static final int REQUIRED_HINTS = ImageConsumer.TOPDOWNLEFTRIGHT | ImageConsumer.COMPLETESCANLINES;

    private ThumbnailFilter(Dimension target) {
        super(target.width, target.height);
    }

    /** Return null to use the normal ImageIO path for small images and unsupported formats or layouts. */
    static BufferedImage read(ImageInputStream input, long size, ImageReader reader, int maxWidth, int maxHeight,
                              ImageCancellationListener listener) throws IOException {
        if (size <= 0 || size > MAX_ENCODED_BYTES) {
            return null;
        }
        String format = reader.getFormatName();
        boolean jpeg = "JPEG".equalsIgnoreCase(format);
        if (!jpeg && !"PNG".equalsIgnoreCase(format)) {
            return null;
        }

        // PNG readers can discard the start of the stream as soon as dimensions are requested.
        byte[] encoded = new byte[(int) size];
        int offset = 0;
        while (offset < encoded.length) {
            listener.checkCancelled();
            int length = Math.min(encoded.length - offset, 65536);
            input.readFully(encoded, offset, length);
            offset += length;
        }
        input.seek(0);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width <= 2L * maxWidth && height <= 2L * maxHeight) {
            return null;
        }
        if (jpeg) {
            Iterator<ImageTypeSpecifier> types = reader.getImageTypes(0);
            if (!types.hasNext() || types.next().getNumBands() > 3) {
                return null;
            }
        }
        listener.checkCancelled();
        Dimension target = ThumbnailRenderer.fit(width, height, maxWidth, maxHeight);
        return average(encoded, target, listener);
    }

    @Override
    public void setHints(int hints) {
        // Otherwise AreaAveragingScaleFilter silently switches to point sampling, which aliases fine grids.
        if ((hints & REQUIRED_HINTS) != REQUIRED_HINTS) {
            consumer.imageComplete(ImageConsumer.IMAGEERROR);
            return;
        }
        super.setHints(hints);
    }

    private static BufferedImage average(byte[] encoded, Dimension target, ImageCancellationListener listener) {
        Image source = Toolkit.getDefaultToolkit().createImage(encoded);
        FilteredImageSource filtered = new FilteredImageSource(source.getSource(), new ThumbnailFilter(target));
        BufferedImage result = new BufferedImage(target.width, target.height, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) result.getRaster().getDataBuffer()).getData();
        PixelGrabber grabber = new PixelGrabber(filtered, 0, 0, target.width, target.height, pixels, 0, target.width);
        try {
            while (!grabber.grabPixels(25)) {
                listener.checkCancelled();
                if ((grabber.getStatus() & (ImageObserver.ERROR | ImageObserver.ABORT)) != 0) {
                    return null;
                }
            }
            return result;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } finally {
            grabber.abortGrabbing();
            source.flush();
        }
    }
}
