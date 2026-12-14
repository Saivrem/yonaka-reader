package org.dustyroom.ui.support.paint;

import lombok.experimental.UtilityClass;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.components.ThumbnailIcon;
import org.dustyroom.ui.utils.BrandAssets;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.ThemeSample;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.Icon;
import javax.swing.ImageIcon;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@UtilityClass
public class PaintFixture {
    public static BufferedImage paint(int width, int height, Consumer<Graphics2D> operation) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            operation.accept(graphics);
            return image;
        } finally {
            graphics.dispose();
        }
    }

    private static BufferedImage render(Icon icon, int scale) {
        return paint(icon.getIconWidth() * scale, icon.getIconHeight() * scale, graphics -> {
            graphics.scale(scale, scale);
            icon.paintIcon(null, graphics, 0, 0);
        });
    }

    public static void checkThemeBackgrounds() {
        ThemeSample[] themes = json("/ui/themes.json", ThemeSample[].class);
        Edt.run(() -> {
            ImageComponent component = new ImageComponent();
            component.setOpaque(true);
            component.setSize(40, 40);
            for (ThemeSample theme : themes) {
                Color color = Color.decode(theme.getBackground());
                component.setBackground(color);
                BufferedImage canvas = paint(40, 40, component::paint);
                checkSolidColor(canvas, color);
            }
        });
    }

    static void checkSolidColor(BufferedImage image, Color color) {
        int[] expected = new int[image.getWidth() * image.getHeight()];
        Arrays.fill(expected, color.getRGB());
        assertArrayEquals(expected, pixels(image), "Full image color " + color);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    public static void checkGridIcon() {
        List<String> expected = text("/ui/grid.txt")
                .lines()
                .toList();
        Edt.run(() -> {
            BufferedImage icon = render(new ReaderIcon(ReaderIconKind.PAGE_GRID, expected.size()), 1);
            assertEquals(expected.size(), icon.getHeight());
            for (int y = 0; y < icon.getHeight(); y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < icon.getWidth(); x++) {
                    row.append(icon.getColorModel().getAlpha(icon.getRGB(x, y)) > 0 ? '#' : '.');
                }
                assertEquals(expected.get(y), row.toString(), "Grid icon row " + y);
            }
        });
    }

    public static void checkBrandIcon(String example, int size) {
        Edt.run(() -> checkVariants(switch (example) {
            case "about" -> BrandAssets.aboutIcon();
            case "welcome" -> BrandAssets.welcomeIcon();
            default -> throw new IllegalArgumentException(example);
        }, size));
    }

    private static void checkVariants(Icon icon, int size) {
        ImageIcon asset = assertInstanceOf(ImageIcon.class, icon);
        assertEquals(size, asset.getIconWidth());
        assertEquals(size, asset.getIconHeight());
        MultiResolutionImage image = assertInstanceOf(MultiResolutionImage.class, asset.getImage());
        assertEquals(3, image.getResolutionVariants().size(), "Number of resolutions");
        for (int scale = 1; scale <= 3; scale++) {
            int sizeInPixels = scale * size;
            BufferedImage source = assertInstanceOf(BufferedImage.class, image.getResolutionVariant(sizeInPixels, sizeInPixels));
            assertEquals(sizeInPixels, source.getWidth());
            assertEquals(sizeInPixels, source.getHeight());
            // The source is premultiplied. Draw it once on the same ARGB surface
            // to include Swing's rounding for partially transparent pixels.
            BufferedImage expected = paint(sizeInPixels, sizeInPixels, graphics -> graphics.drawImage(source, 0, 0, null));
            BufferedImage painted = render(asset, scale);
            assertArrayEquals(pixels(expected), pixels(painted), "Swing must choose the " + scale + "x image");
            if (scale == 2) {
                int start = size / 2;
                assertArrayEquals(source.getRGB(start, start, size, size, null, 0, size),
                        painted.getRGB(start, start, size, size, null, 0, size), "Unchanged central pixels");
            }
        }
    }

    public static void checkRetinaStripes(int width, int height, int logicalWidth, int logicalHeight) {
        BufferedImage source = paint(width, height, graphics -> {
            graphics.setColor(Color.BLACK);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(Color.WHITE);
            for (int x = 1; x < width; x += 2) {
                graphics.drawLine(x, 0, x, height - 1);
            }
        });
        Edt.run(() -> {
            ThumbnailIcon icon = new ThumbnailIcon(source);
            assertEquals(logicalWidth, icon.getIconWidth());
            assertEquals(logicalHeight, icon.getIconHeight());
            BufferedImage painted = render(icon, 2);
            assertArrayEquals(pixels(source), pixels(painted), "Physical pixel stripes");
        });
    }
}
