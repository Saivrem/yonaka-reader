package org.dustyroom.ui;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.paint.PaintFixture;
import org.dustyroom.ui.utils.BrandAssets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

@Isolated
class BrandAssetsTest {
    @BeforeAll
    static void loadAssets() {
        BrandAssets.load();
    }

    @ParameterizedTest(name = "{0} at {1} logical pixels")
    @CsvFileSource(resources = "/ui/brand.csv")
    void iconsKeepLogicalDimensionsAndProvideRetinaPixels(String example, int size) {
        Edt.run(() -> PaintFixture.checkBrandIcon(switch (example) {
            case "about" -> BrandAssets.aboutIcon();
            case "welcome" -> BrandAssets.welcomeIcon();
            default -> throw new IllegalArgumentException(example);
        }, size));
    }
}
