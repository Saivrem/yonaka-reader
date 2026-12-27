package org.dustyroom.be.sources;

import lombok.extern.slf4j.Slf4j;
import org.dustyroom.be.sources.pdfium.Pdfium;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** PDFium is process-global and not thread-safe, even across different documents. */
@Slf4j
final class PdfiumRenderer {
    private static CompletableFuture<PdfiumRenderer> shared;

    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new PriorityBlockingQueue<>(), Thread.ofPlatform().daemon().name("reader-pdfium").factory());
    private final PdfiumLibrary library = new PdfiumLibrary();
    private final Pdfium engine;
    private long sequence;

    /** Start once, in parallel with PDFBox opening the first PDF. Native calls stay on the PDFium worker. */
    static synchronized CompletableFuture<PdfiumRenderer> start() {
        if (shared == null) {
            shared = CompletableFuture.supplyAsync(PdfiumRenderer::create);
        }
        return shared;
    }

    static PdfiumRenderer instance() {
        return start().join();
    }

    private static PdfiumRenderer create() {
        String platform = PdfiumLibrary.platform();
        String override = System.getProperty("yonaka.pdfium.path");
        if (platform == null || override != null && override.isBlank()) {
            return null;
        }

        try {
            PdfiumRenderer renderer = new PdfiumRenderer(platform, override);
            log.info("PDFium renderer enabled for {}", platform);
            return renderer;
        } catch (IOException | RuntimeException | LinkageError failure) {
            log.warn("PDFium unavailable, using PDFBox", failure);
            return null;
        }
    }

    private PdfiumRenderer(String platform, String override) throws IOException {
        try {
            engine = submit(false, () -> library.open(platform, override)).await();
        } catch (IOException | RuntimeException | Error failure) {
            worker.close();
            throw failure;
        }

        try {
            Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("close-pdfium").unstarted(this::close));
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    BufferedImage render(Path file, int index, int count, int rotation, float widthPoints, float heightPoints,
                         int width, int height, BooleanSupplier cancelled, boolean preview,
                         AtomicBoolean useFallback) throws IOException {
        return submit(preview, () -> {
            // Publish a failure before another queued request for this document can start.
            if (useFallback.get()) {
                return null;
            }
            try {
                return engine.render(file, index, count, rotation, widthPoints, heightPoints, width, height, cancelled);
            } catch (IOException | LinkageError failure) {
                useFallback.set(true);
                throw failure;
            }
        }).await();
    }

    private synchronized <T> PdfiumTask<T> submit(boolean preview, Callable<T> action) {
        PdfiumTask<T> task = new PdfiumTask<>(preview, sequence++, action);
        worker.execute(task);
        return task;
    }

    private void close() {
        PdfiumTask<Void> shutdown;
        synchronized (this) {
            shutdown = submit(true, () -> {
                try (library) {
                    engine.close();
                }
                return null;
            });
            worker.shutdown();
        }
        worker.close();
        try {
            shutdown.await();
        } catch (IOException | RuntimeException | LinkageError failure) {
            log.warn("Could not shut down PDFium", failure);
        }
    }
}
