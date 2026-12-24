package org.dustyroom.support.books;

import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;

import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class CmykFixture {
    protected WritableRaster raster(String pattern, int width, int height) {
        if ("offset".equals(pattern)) {
            return raster("gradient", width, height + 1).createWritableChild(0, 1, width, height, 0, 0, null);
        }

        int[] bands = "reversed".equals(pattern) ? new int[]{3, 2, 1, 0} : new int[]{0, 1, 2, 3};
        WritableRaster raster = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, width, height,
                width * 4, 4, bands, null);
        IntBuffer input = ByteBuffer.wrap(bytes(raster)).order(ByteOrder.nativeOrder()).asIntBuffer();
        for (int i = 0; i < input.capacity(); i++) {
            int key = switch (pattern) {
                case "blank" -> 0;
                case "noise" -> i * 0x1f123bb5;
                case "gradient", "reversed" -> (i / 16) * 0x01020305;
                // Both keys map to slot zero. Include hits between evictions to exercise the palette.
                case "collisions" -> i % 3 == 1 ? 0x00050430 : 0;
                case "unique middle" -> i >= 65536 && i < 131072 ? i : 0;
                default -> throw new IllegalArgumentException(pattern);
            };
            input.put(key);
        }
        return raster;
    }

    protected void expectStockConversion(PDDeviceCMYK converter, WritableRaster input) throws IOException {
        byte[] original = bytes(input).clone();
        BufferedImage expected = new StockCmyk().toRGBImage(input);

        BufferedImage actual = converter.toRGBImage(input);

        assertArrayEquals(original, bytes(input));
        assertEquals(expected.getType(), actual.getType());
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        assertArrayEquals(pixels(expected), pixels(actual));
    }

    protected void expectConcurrentConversions(PDDeviceCMYK converter) throws InterruptedException, ExecutionException {
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Void> first = convert(executor, converter, "gradient");
            Future<Void> second = convert(executor, converter, "collisions");
            first.get();
            second.get();
        }
    }

    private Future<Void> convert(ExecutorService executor, PDDeviceCMYK converter, String pattern) {
        return executor.submit(() -> {
            expectStockConversion(converter, raster(pattern, 1024, 513));
            return null;
        });
    }

    private byte[] bytes(WritableRaster raster) {
        return ((DataBufferByte) raster.getDataBuffer()).getData();
    }
}
