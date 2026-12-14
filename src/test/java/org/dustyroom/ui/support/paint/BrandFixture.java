package org.dustyroom.ui.support.paint;

import org.dustyroom.ui.utils.BrandAssets;
import org.junit.jupiter.api.parallel.Isolated;

import java.awt.image.BufferedImage;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import javax.swing.Icon;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Isolated
public abstract class BrandFixture {
    protected void withLoadedAssets(Runnable check) throws ReflectiveOperationException {
        // BrandAssets exposes startup loading but no reset. Resolve all three handles
        // before changing the cache so a renamed field cannot leave a partial restore.
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(BrandAssets.class, MethodHandles.lookup());
        VarHandle windowIcons = lookup.findStaticVarHandle(BrandAssets.class, "windowIcons", List.class);
        VarHandle aboutIcon = lookup.findStaticVarHandle(BrandAssets.class, "aboutIcon", Icon.class);
        VarHandle welcomeIcon = lookup.findStaticVarHandle(BrandAssets.class, "welcomeIcon", Icon.class);

        List<BufferedImage> windows = BrandAssets.windowIcons();
        Icon about = BrandAssets.aboutIcon();
        Icon welcome = BrandAssets.welcomeIcon();
        try {
            BrandAssets.load();
            check.run();
        } finally {
            windowIcons.set(windows);
            aboutIcon.set(about);
            welcomeIcon.set(welcome);
        }
    }

    protected void checkCleanupOnFailure() {
        List<BufferedImage> windows = BrandAssets.windowIcons();
        Icon about = BrandAssets.aboutIcon();
        Icon welcome = BrandAssets.welcomeIcon();
        AssertionError interrupted = new AssertionError("Interrupted after loading icons");
        AssertionError failure = assertThrows(AssertionError.class, () -> withLoadedAssets(() -> {
            throw interrupted;
        }));

        assertSame(interrupted, failure);
        assertSame(windows, BrandAssets.windowIcons());
        assertSame(about, BrandAssets.aboutIcon());
        assertSame(welcome, BrandAssets.welcomeIcon());
    }
}
