package org.dustyroom.be.sources;

import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.DefaultResourceCache;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Keep fonts and other shared resources without duplicating the reader's page image cache. */
@RequiredArgsConstructor
final class PdfResourceCache extends DefaultResourceCache {
    private final BooleanSupplier cancelled;

    /** Exit an obsolete render between PDF objects, leaving document cleanup to its owner. */
    @Override
    public PDXObject getXObject(COSObject key) {
        if (cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
        return super.getXObject(key);
    }

    @Override
    public void put(COSObject key, PDXObject object) {
        if (!(object instanceof PDImageXObject)) {
            super.put(key, object);
        }
    }
}
