package org.dustyroom.be.sources.pdfium;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** One process-wide PDFium runtime. The owning worker performs all calls, including shutdown. */
public final class Pdfium implements AutoCloseable {
    // public/fpdfview.h, public/fpdf_edit.h and public/fpdf_progressive.h
    private static final int FPDF_BITMAP_BGRA = 4;
    private static final int FPDF_ANNOT = 1;
    private static final int FPDF_RENDER_TOBECONTINUED = 1;
    private static final int FPDF_RENDER_DONE = 2;

    private final Thread owner = Thread.currentThread();
    private final Arena arena = Arena.ofConfined();
    private final SymbolLookup library;
    private final MethodHandle destroyLibrary;
    private final MethodHandle loadDocument;
    private final MethodHandle lastError;
    private final MethodHandle pageCount;
    private final MethodHandle closeDocument;
    private final MethodHandle loadPage;
    private final MethodHandle pageRotation;
    private final MethodHandle pageWidth;
    private final MethodHandle pageHeight;
    private final MethodHandle closePage;
    private final MethodHandle createBitmap;
    private final MethodHandle destroyBitmap;
    private final MethodHandle start;
    private final MethodHandle resume;
    private final MethodHandle finish;
    private final MemorySegment pause;

    /**
     * Load the selected library and resolve all entry points before initializing PDFium.
     * @throws IOException if the library or platform does not support this renderer
     */
    public Pdfium(Path path) throws IOException {
        try {
            if (ADDRESS.byteSize() != 8 || ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) {
                throw new IOException("PDFium requires a 64-bit little-endian platform");
            }
            library = SymbolLookup.libraryLookup(path.toAbsolutePath(), arena);
            MethodHandle init = bind("FPDF_InitLibrary", FunctionDescriptor.ofVoid());
            destroyLibrary = bind("FPDF_DestroyLibrary", FunctionDescriptor.ofVoid());
            loadDocument = bind("FPDF_LoadDocument", FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
            lastError = bind("FPDF_GetLastError",
                    FunctionDescriptor.of(Linker.nativeLinker().canonicalLayouts().get("long")));
            pageCount = bind("FPDF_GetPageCount", FunctionDescriptor.of(JAVA_INT, ADDRESS));
            closeDocument = bind("FPDF_CloseDocument", FunctionDescriptor.ofVoid(ADDRESS));
            loadPage = bind("FPDF_LoadPage", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT));
            pageRotation = bind("FPDFPage_GetRotation", FunctionDescriptor.of(JAVA_INT, ADDRESS));
            pageWidth = bind("FPDF_GetPageWidthF", FunctionDescriptor.of(JAVA_FLOAT, ADDRESS));
            pageHeight = bind("FPDF_GetPageHeightF", FunctionDescriptor.of(JAVA_FLOAT, ADDRESS));
            closePage = bind("FPDF_ClosePage", FunctionDescriptor.ofVoid(ADDRESS));
            createBitmap = bind("FPDFBitmap_CreateEx",
                    FunctionDescriptor.of(ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT));
            destroyBitmap = bind("FPDFBitmap_Destroy", FunctionDescriptor.ofVoid(ADDRESS));
            start = bind("FPDF_RenderPageBitmap_Start", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS,
                    JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS));
            resume = bind("FPDF_RenderPage_Continue", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS));
            finish = bind("FPDF_RenderPage_Close", FunctionDescriptor.ofVoid(ADDRESS));
            pause = createPause();
            init.invokeExact();
        } catch (Throwable failure) {
            arena.close();
            if (failure instanceof Error error && !(error instanceof LinkageError)) {
                throw error;
            }
            throw new IOException("Cannot initialize PDFium", failure);
        }
    }

    private MethodHandle bind(String name, FunctionDescriptor signature) throws IOException {
        MemorySegment symbol = library.find(name).orElseThrow(() -> new IOException("Missing PDFium symbol " + name));
        return Linker.nativeLinker().downcallHandle(symbol, signature);
    }

    private MemorySegment createPause() {
        // Always yield to Java. A cancellation supplier must never throw through a native callback.
        MethodHandle alwaysPause = MethodHandles.dropArguments(MethodHandles.constant(int.class, 1), 0, MemorySegment.class);
        MemorySegment callback = Linker.nativeLinker().upcallStub(alwaysPause, FunctionDescriptor.of(JAVA_INT, ADDRESS), arena);
        // IFSDK_PAUSE on 64-bit platforms: int version, padding, callback, null user data.
        MemorySegment result = arena.allocate(24, 8);
        result.set(JAVA_INT, 0, 1);
        result.set(ADDRESS, 8, callback);
        return result;
    }

    /**
     * Render one independently opened page, including non-interactive annotations, onto white.
     * The index is zero-based. Rotation is clockwise in degrees, dimensions are the rotated crop size in points.
     * @throws IOException if the document or page disagrees with the index, or if rendering fails
     * @throws CancellationException if the caller cancels before the result is copied to Java
     */
    public BufferedImage render(Path file, int index, int count, int rotation, float widthPoints, float heightPoints,
                                int width, int height, BooleanSupplier cancelled) throws IOException {
        checkOwner();
        checkCancelled(cancelled);
        if (index < 0 || index >= count || width <= 0 || height <= 0
                || (long) width * height > Integer.MAX_VALUE / Integer.BYTES) {
            throw new IOException("Invalid PDFium page or raster size");
        }

        try (Arena frame = Arena.ofConfined()) {
            MemorySegment document = open(frame, file);
            try {
                if ((int) pageCount.invokeExact(document) != count) {
                    throw new IOException("PDFium page count mismatch");
                }
                MemorySegment page = (MemorySegment) loadPage.invokeExact(document, index);
                if (page.equals(MemorySegment.NULL)) {
                    throw new IOException("FPDF_LoadPage failed");
                }
                try {
                    if ((int) pageRotation.invokeExact(page) * 90 != rotation) {
                        throw new IOException("PDFium page rotation mismatch");
                    }
                    if (!matches((float) pageWidth.invokeExact(page), widthPoints)
                            || !matches((float) pageHeight.invokeExact(page), heightPoints)) {
                        throw new IOException("PDFium page size mismatch");
                    }
                    return raster(frame, page, width, height, cancelled);
                } finally {
                    closePage.invokeExact(page);
                }
            } finally {
                closeDocument.invokeExact(document);
            }
        } catch (IOException | RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IOException("PDFium rendering failed", failure);
        }
    }

    private MemorySegment open(Arena frame, Path file) throws Throwable {
        MemorySegment name = frame.allocateFrom(file.toAbsolutePath().toString());
        MemorySegment document = (MemorySegment) loadDocument.invokeExact(name, MemorySegment.NULL);
        if (!document.equals(MemorySegment.NULL)) {
            return document;
        }

        // unsigned long is 32 bits on Windows and 64 bits on macOS and Linux.
        long code = lastError.type().returnType() == int.class
                ? Integer.toUnsignedLong((int) lastError.invokeExact()) : (long) lastError.invokeExact();
        throw new IOException("FPDF_LoadDocument failed with code " + code);
    }

    private static boolean matches(float actual, float expected) {
        // Allow subpixel roundoff in the two parsers' crop-box calculations.
        return actual > 0 && expected > 0 && Math.abs(actual - expected) <= 0.001f;
    }

    private BufferedImage raster(Arena frame, MemorySegment page, int width, int height,
                                 BooleanSupplier cancelled) throws Throwable {
        checkCancelled(cancelled);
        int stride = width * Integer.BYTES;
        MemorySegment data = frame.allocate((long) stride * height, Integer.BYTES);
        data.fill((byte) 0xff);
        MemorySegment bitmap = (MemorySegment) createBitmap.invokeExact(width, height, FPDF_BITMAP_BGRA, data, stride);
        if (bitmap.equals(MemorySegment.NULL)) {
            throw new IOException("FPDFBitmap_CreateEx failed");
        }
        try {
            draw(bitmap, page, width, height, cancelled);
        } finally {
            destroyBitmap.invokeExact(bitmap);
        }

        checkCancelled(cancelled);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        MemorySegment.ofArray(pixels).copyFrom(data);
        return image;
    }

    private void draw(MemorySegment bitmap, MemorySegment page, int width, int height,
                      BooleanSupplier cancelled) throws Throwable {
        int status = (int) start.invokeExact(bitmap, page, 0, 0, width, height, 0, FPDF_ANNOT, pause);
        try {
            while (status == FPDF_RENDER_TOBECONTINUED) {
                checkCancelled(cancelled);
                status = (int) resume.invokeExact(page, pause);
            }
            if (status != FPDF_RENDER_DONE) {
                throw new IOException("PDFium render status " + status);
            }
        } finally {
            finish.invokeExact(page);
        }
    }

    private static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
    }

    private void checkOwner() {
        if (owner != Thread.currentThread() || !arena.scope().isAlive()) {
            throw new IllegalStateException("PDFium runtime unavailable on this thread");
        }
    }

    @Override
    public void close() {
        if (!arena.scope().isAlive()) {
            return;
        }
        checkOwner();
        try (arena) {
            destroyLibrary.invokeExact();
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Cannot shut down PDFium", failure);
        }
    }
}
