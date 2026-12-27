package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.PageRef;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** Exercises the reader's normal page path using the engine and dependencies in the packaged JAR. */
public final class PackagedPdfiumSmoke {
    private int[] layeredSize;
    private int[] stripeColors;

    public void verify(Path samples) {
        String platform = PdfiumLibrary.platform();
        String expected = System.getenv("YONAKA_EXPECTED_PDFIUM");
        if (expected != null && !expected.equals(platform)) {
            throw new AssertionError("Expected PDFium platform %s, detected %s".formatted(expected, platform));
        }

        String override = System.getProperty("yonaka.pdfium.path");
        if (override != null && !override.isBlank()) {
            throw new AssertionError("An external PDFium library would bypass the packaged library check");
        }
        boolean nativeRequired = platform != null && override == null;
        String engine = nativeRequired ? "PDFium " + platform : "PDFBox";
        // The fixtures have the same expected stripes. Only PDFium handles the rotated stamp in layered.pdf.
        Path document = samples.resolve(nativeRequired ? "layered.pdf" : "invalid-rotation.pdf");

        try (PageSource source = PageSourceFactory.create(document.toFile())) {
            boolean nativeAvailable = PdfiumRenderer.instance() != null;
            if (nativeAvailable != nativeRequired || source.isRenderingSerialized() != nativeRequired) {
                throw new AssertionError("Expected " + engine + " when opening the packaged PDF sample");
            }

            PageRef first = source.getPages().getFirst();
            BufferedImage image = source.detachedLoad(first).get().getImage();
            if (source.isRenderingSerialized() != nativeRequired) {
                throw new AssertionError("The sample did not finish rendering with " + engine);
            }
            checkPixels(image);
        }
        System.out.println("Packaged PDF rendering passed with " + engine);
    }

    private void checkPixels(BufferedImage image) {
        int width = layeredSize[0];
        int height = layeredSize[1];
        if (image.getWidth() != width || image.getHeight() != height) {
            throw new AssertionError("Expected %dx%d PDF image, received %dx%d"
                    .formatted(width, height, image.getWidth(), image.getHeight()));
        }

        for (int x = 0; x < width; x++) {
            int expected = stripeColors[x * stripeColors.length / width];
            for (int y = 0; y < height; y++) {
                int actual = image.getRGB(x, y);
                if (actual != expected) {
                    throw new AssertionError("PDF pixel (%d, %d) expected %08x, got %08x"
                            .formatted(x, y, expected, actual));
                }
            }
        }
    }
}
