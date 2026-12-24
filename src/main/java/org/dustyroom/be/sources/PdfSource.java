package org.dustyroom.be.sources;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.utils.FileUtils;

import java.io.File;
import java.io.IOException;
import java.util.List;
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
        int number = pageIndex(ref);
        try {
            PDRectangle bounds = bounds(document.getPage(number));
            float scale = scale(bounds, MAX_SIDE, MAX_SIDE);
            return new PageShape(Math.max(1, (int) (bounds.getWidth() * scale)),
                    Math.max(1, (int) (bounds.getHeight() * scale)));
        } catch (IOException | RuntimeException e) {
            throw new PageSourceException(I18n.text("pdf.page", number + 1, volumeRoot.getName()), volumeRoot, e);
        }
    }

    @Override
    public Picture load(PageRef page) {
        return load(page, MAX_SIDE, MAX_SIDE);
    }

    @Override
    public Picture load(PageRef page, int maxWidth, int maxHeight) {
        return render(document, volumeRoot, page, pageIndex(page), maxWidth, maxHeight);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page) {
        return detachedLoad(page, MAX_SIDE, MAX_SIDE);
    }

    @Override
    public Supplier<Picture> detachedLoad(PageRef page, int maxWidth, int maxHeight, BooleanSupplier cancelled) {
        int number = pageIndex(page);
        File source = volumeRoot;
        DocumentVersion expected = version;
        return () -> {
            try (PDDocument independent = open(source)) {
                expected.verify();
                independent.setResourceCache(new PdfResourceCache(cancelled));
                return render(independent, source, page, number, maxWidth, maxHeight);
            } catch (IOException e) {
                throw new PageSourceException(I18n.text("pdf.open", source.getName()), source, e);
            }
        };
    }

    @Override
    public Supplier<Picture> detachedPreview(PageRef page, BooleanSupplier cancelled) {
        PageShape full = shape(page);
        // Rounding the short edge first can shrink a narrow page by much more than a factor of three.
        int side = Math.ceilDiv(Math.max(full.getWidth(), full.getHeight()), 3);
        return detachedLoad(page, side, side, cancelled);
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

    private static PDRectangle bounds(PDPage page) {
        PDRectangle crop = page.getCropBox();
        return page.getRotation() % 180 == 0 ? crop : new PDRectangle(crop.getHeight(), crop.getWidth());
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

    private static Picture render(PDDocument document, File file, PageRef ref, int number, int maxWidth, int maxHeight) {
        try {
            float scale = scale(bounds(document.getPage(number)), maxWidth, maxHeight);
            PDFRenderer renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);
            return new Picture(renderer.renderImage(number, scale, ImageType.RGB), ref.getMetadata());
        } catch (IOException | RuntimeException e) {
            throw new PageSourceException(I18n.text("pdf.page", number + 1, file.getName()), file, e);
        }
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
