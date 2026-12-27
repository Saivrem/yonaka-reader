package org.dustyroom.be.sources;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ThumbnailRenderer;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.utils.FileUtils;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;

@Slf4j
final class PdfSource implements PageSource {
    // 288 dpi on typical pages. Cap the RGB raster at 32 MiB and also limit very narrow pages.
    private static final int MAX_PIXELS = 8 * 1024 * 1024;
    private static final int MAX_SIDE = 8192;

    static {
        PdfiumRenderer.start();
        // PDFBox shares this converter across documents. Install it once before any Reader render.
        if (PDDeviceCMYK.INSTANCE.getClass() == PDDeviceCMYK.class
                && System.getProperty("org.apache.pdfbox.rendering.UsePureJavaCMYKConversion") == null) {
            PDDeviceCMYK.INSTANCE = new PdfCmyk();
        }
    }

    @Getter
    private final File volumeRoot;
    private final DocumentVersion version;
    @Getter
    private List<PageRef> pages;
    private PDDocument document;
    private final AtomicBoolean useFallback = new AtomicBoolean();

    PdfSource(File file) {
        volumeRoot = file;
        version = new DocumentVersion(file);
        document = open(file);
        try {
            version.verify();
            document.setResourceCache(new PdfResourceCache(() -> false));
            int count = document.getNumberOfPages();
            if (count == 0) {
                throw new PageSourceException(I18n.text("pdf.empty", file.getName()), file);
            }
            pages = IntStream
                    .rangeClosed(1, count)
                    .mapToObj(this::pageRef)
                    .toList();
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private static PDDocument open(File file) {
        try {
            return Loader.loadPDF(file);
        } catch (InvalidPasswordException e) {
            throw new PageSourceException(I18n.text("pdf.password", file.getName()), file, e);
        } catch (IOException e) {
            throw new PageSourceException(I18n.text("pdf.open", file.getName()), file, e);
        }
    }

    private PageRef pageRef(int number) {
        String id = Integer.toString(number);
        return new PageRef(new PageKey(volumeRoot.getPath(), id),
                new PictureMetadata(id, volumeRoot.getName(), volumeRoot.getParentFile()));
    }

    @Override
    public Predicate<File> getVolumeFilter() {
        return FileUtils.isPdf;
    }

    @Override
    public AnimationClip animation(PageRef page) {
        validatePage(page);
        return null;
    }

    @Override
    public PageShape shape(PageRef ref) {
        return shape(ref, MAX_SIDE, MAX_SIDE);
    }

    private PageShape shape(PageRef ref, int maxWidth, int maxHeight) {
        int number = pageIndex(ref);
        try {
            PDPage page = document.getPage(number);
            return dimensions(bounds(page.getCropBox(), page.getRotation()), maxWidth, maxHeight);
        } catch (IOException | RuntimeException e) {
            throw pageFailure(number, e);
        }
    }

    @Override
    public Picture load(PageRef page) {
        return load(page, MAX_SIDE, MAX_SIDE);
    }

    @Override
    public Picture load(PageRef page, int maxWidth, int maxHeight) {
        return prepare(page, maxWidth, maxHeight, () -> false, document).get();
    }

    @Override
    public BufferedImage coverFromFirstPage(BufferedImage firstPage) {
        version.verify();
        PageShape size = shape(pages.getFirst(), ThumbnailRenderer.COVER_WIDTH, ThumbnailRenderer.COVER_HEIGHT);
        BufferedImage cover = ThumbnailRenderer.resize(firstPage, size.getWidth(), size.getHeight());
        version.verify();
        return cover;
    }

    @Override
    public boolean isRenderingSerialized() {
        return !useFallback.get() && PdfiumRenderer.instance() != null;
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        return detachedLoad(page, MAX_SIDE, MAX_SIDE);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, BooleanSupplier cancelled) {
        return detachedLoad(page, MAX_SIDE, MAX_SIDE, cancelled);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight) {
        return detachedLoad(page, maxWidth, maxHeight, () -> false);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        return prepare(page, maxWidth, maxHeight, cancelled, null);
    }

    private Supplier<Picture> prepare(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled,
                                      PDDocument direct) {
        int number = pageIndex(page);
        Supplier<BufferedImage> nativePage = preparePdfium(number, maxWidth, maxHeight, cancelled);
        return () -> {
            version.verify();
            try {
                BufferedImage image = null;
                if (nativePage != null && !useFallback.get()) {
                    image = nativePage.get();
                }
                if (image == null) {
                    if (cancelled.getAsBoolean()) {
                        throw new CancellationException();
                    }
                    image = renderPdfBox(direct, number, maxWidth, maxHeight, cancelled);
                }
                version.verify();
                return new Picture(image, page.getMetadata());
            } catch (PageSourceException failure) {
                throw failure;
            } catch (IOException | RuntimeException failure) {
                throw pageFailure(number, failure);
            }
        };
    }

    /** Capture geometry on the index owner. Detached workers never consult its PDDocument. */
    private Supplier<BufferedImage> preparePdfium(int number, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        PdfiumRenderer renderer = useFallback.get() ? null : PdfiumRenderer.instance();
        if (renderer == null) {
            return null;
        }

        int count = pages.size();
        boolean preview = maxWidth < MAX_SIDE || maxHeight < MAX_SIDE;
        try {
            PDPage page = document.getPage(number);
            // FPDF_ANNOT omits form widgets. Let PDFBox paint their appearances on this page only.
            if (!page.getAnnotations(PDAnnotationWidget.class::isInstance).isEmpty()) {
                return null;
            }

            int rotation = page.getRotation();
            PDRectangle crop = bounds(page.getCropBox(), rotation);
            float width = crop.getWidth();
            float height = crop.getHeight();
            PageShape size = dimensions(crop, maxWidth, maxHeight);
            return () -> {
                try {
                    return renderer.render(volumeRoot.toPath(), number, count, rotation, width, height,
                            size.getWidth(), size.getHeight(), cancelled, preview, useFallback);
                } catch (IOException | LinkageError failure) {
                    log.warn("PDFium failed on page {}, using PDFBox for this document", number + 1, failure);
                    return null;
                }
            };
        } catch (IOException | RuntimeException failure) {
            throw pageFailure(number, failure);
        }
    }

    private BufferedImage renderPdfBox(PDDocument direct, int number, int maxWidth, int maxHeight,
                                       BooleanSupplier cancelled) throws IOException {
        if (direct != null) {
            return render(direct, number, maxWidth, maxHeight);
        }
        try (PDDocument independent = open(volumeRoot)) {
            version.verify();
            independent.setResourceCache(new PdfResourceCache(cancelled));
            return render(independent, number, maxWidth, maxHeight);
        }
    }

    private PageSourceException pageFailure(int number, Throwable failure) {
        return new PageSourceException(I18n.text("pdf.page", number + 1, volumeRoot.getName()), volumeRoot, failure);
    }

    private int pageIndex(PageRef page) {
        validatePage(page);
        return Integer.parseInt(page.getKey().pageId()) - 1;
    }

    private void validatePage(PageRef page) {
        if (document == null) {
            throw new PageSourceException(I18n.text("pdf.closed"), volumeRoot);
        }
        if (!page.getKey().sourceId().equals(volumeRoot.getPath())) {
            throw new PageSourceException(I18n.text("errors.wrong_source"), volumeRoot);
        }
    }

    private static PDRectangle bounds(PDRectangle crop, int rotation) {
        return rotation % 180 == 0 ? crop : new PDRectangle(crop.getHeight(), crop.getWidth());
    }

    private static float scale(PDRectangle bounds, int maxWidth, int maxHeight) throws IOException {
        double width = bounds.getWidth();
        double height = bounds.getHeight();
        if (!(width > 0 && height > 0 && Double.isFinite(width * height))) {
            throw new IOException("Invalid PDF page dimensions");
        }
        double fit = Math.min(Math.min(maxWidth, MAX_SIDE) / width, Math.min(maxHeight, MAX_SIDE) / height);
        return (float) Math.min(4, Math.min(fit, Math.sqrt(MAX_PIXELS / (width * height))));
    }

    private static PageShape dimensions(PDRectangle bounds, int maxWidth, int maxHeight) throws IOException {
        float scale = scale(bounds, maxWidth, maxHeight);
        return new PageShape(Math.max(1, (int) (bounds.getWidth() * scale)),
                Math.max(1, (int) (bounds.getHeight() * scale)));
    }

    private static BufferedImage render(PDDocument document, int number, int maxWidth, int maxHeight) throws IOException {
        PDPage page = document.getPage(number);
        float scale = scale(bounds(page.getCropBox(), page.getRotation()), maxWidth, maxHeight);
        PDFRenderer renderer = new PDFRenderer(document);
        renderer.setSubsamplingAllowed(true);
        return renderer.renderImage(number, scale, ImageType.RGB);
    }

    @Override
    public void close() {
        if (document == null) {
            return;
        }
        try {
            document.close();
        } catch (IOException e) {
            log.warn("Could not close PDF {}", volumeRoot, e);
        } finally {
            document = null;
            pages = List.of();
        }
    }
}
