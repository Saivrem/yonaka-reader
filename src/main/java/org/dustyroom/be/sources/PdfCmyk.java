package org.dustyroom.be.sources;

import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.awt.image.PixelInterleavedSampleModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Reuse exact DeviceCMYK conversions within one image, keeping PDFBox's ICC transform. */
final class PdfCmyk extends PDDeviceCMYK {
    private static final VarHandle WORD = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.nativeOrder());
    private static final int TABLE_BITS = 18;
    private static final int SAMPLE_BITS = 11;
    private static final int SAMPLE_RUNS = 16;
    private static final int RUN_LENGTH = (1 << SAMPLE_BITS) / SAMPLE_RUNS;
    private static final int SIDE = 256;
    private static final int BATCH = SIDE * SIDE;
    private static final int RGB = 0x00ffffff;
    private static final int READY = 0x01000000;

    @Override
    protected BufferedImage toRGBImageAWT(WritableRaster raster, ColorSpace colorSpace) {
        if (!usePalette(raster)) {
            return super.toRGBImageAWT(raster, colorSpace);
        }

        BufferedImage result = new BufferedImage(raster.getWidth(), raster.getHeight(), BufferedImage.TYPE_INT_RGB);
        int[] pixels = ((DataBufferInt) result.getRaster().getDataBuffer()).getData();
        byte[] input = ((DataBufferByte) raster.getDataBuffer()).getData();

        // All work buffers belong to this call, including when page and thumbnail renders overlap.
        int[] keys = new int[1 << TABLE_BITS];
        int[] values = new int[keys.length];
        WritableRaster palette = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, SIDE, SIDE, 4, null);
        byte[] colors = ((DataBufferByte) palette.getDataBuffer()).getData();
        for (int start = 0; start < pixels.length; start += BATCH) {
            int end = Math.min(start + BATCH, pixels.length);
            int count = 0;
            for (int i = start; i < end; i++) {
                int key = (int) WORD.get(input, i * 4);
                int slot = slot(key, TABLE_BITS);
                int value = values[slot];
                // Zero is empty. Negative values index this batch, positive values hold RGB.
                if (value == 0 || keys[slot] != key) {
                    keys[slot] = key;
                    WORD.set(colors, count * 4, key);
                    value = ~count;
                    values[slot] = value;
                    count++;
                }
                pixels[i] = value < 0 ? value : value & RGB;
            }
            if (count == 0) {
                continue;
            }

            int[] converted = convert(palette, count, colorSpace);
            for (int i = 0; i < count; i++) {
                int key = (int) WORD.get(colors, i * 4);
                values[slot(key, TABLE_BITS)] = READY | (converted[i] & RGB);
            }
            // A collision can evict a color, but each pending pixel keeps its own palette index.
            for (int i = start; i < end; i++) {
                if (pixels[i] < 0) {
                    pixels[i] = converted[~pixels[i]] & RGB;
                }
            }
        }
        return result;
    }

    static boolean usePalette(WritableRaster raster) {
        int width = raster.getWidth();
        int height = raster.getHeight();
        return width > 1 && height > 1 && (long) width * height >= BATCH
                && raster.getDataBuffer() instanceof DataBufferByte bytes
                && bytes.getOffset() == 0 && bytes.getNumBanks() == 1
                && raster.getSampleModel() instanceof PixelInterleavedSampleModel model
                && model.getPixelStride() == 4 && model.getScanlineStride() == 4 * width
                && Arrays.equals(model.getBandOffsets(), new int[]{0, 1, 2, 3})
                && raster.getMinX() == 0 && raster.getMinY() == 0
                && raster.getSampleModelTranslateX() == 0 && raster.getSampleModelTranslateY() == 0
                && hasRepeats(bytes.getData(), width * height);
    }

    private static boolean hasRepeats(byte[] data, int pixels) {
        // Skip the large tables unless roughly one run's worth of sampled colors repeats.
        int[] sample = new int[1 << SAMPLE_BITS];
        int hits = 0;
        for (int run = 0; run < SAMPLE_RUNS; run++) {
            int start = run * (pixels / SAMPLE_RUNS);
            for (int i = start; i < start + RUN_LENGTH; i++) {
                int key = (int) WORD.get(data, i * 4);
                int slot = slot(key, SAMPLE_BITS);
                if (sample[slot] == key) {
                    hits++;
                    if (hits >= RUN_LENGTH) {
                        return true;
                    }
                }
                sample[slot] = key;
            }
        }
        return false;
    }

    private static int slot(int key, int bits) {
        return ((key ^ (key >>> 16)) * 0x9e3779b9) >>> (Integer.SIZE - bits);
    }

    private int[] convert(WritableRaster palette, int count, ColorSpace colorSpace) {
        // PDFBox switches to Graphics.drawImage for one row. Keep the ICC path even for a short tail.
        int rows = Math.max(2, Math.ceilDiv(count, SIDE));
        WritableRaster samples = palette.createWritableChild(0, 0, SIDE, rows, 0, 0, null);
        BufferedImage converted = super.toRGBImageAWT(samples, colorSpace);
        return ((DataBufferInt) converted.getRaster().getDataBuffer()).getData();
    }
}
