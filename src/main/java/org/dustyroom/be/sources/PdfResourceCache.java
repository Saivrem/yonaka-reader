package org.dustyroom.be.sources;

import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.DefaultResourceCache;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/** Keep fonts and other shared resources without duplicating the reader's page image cache. */
final class PdfResourceCache extends DefaultResourceCache {
    @Override
    public void put(COSObject key, PDXObject object) {
        if (!(object instanceof PDImageXObject)) {
            super.put(key, object);
        }
    }
}
