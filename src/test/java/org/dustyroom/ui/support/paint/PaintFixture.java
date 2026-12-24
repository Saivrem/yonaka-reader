package org.dustyroom.ui.support.paint;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.components.ThumbnailIcon;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.ThemeSample;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.function.Consumer;
import javax.swing.Icon;
import javax.swing.JScrollPane;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@UtilityClass
public class PaintFixture {
    public static BufferedImage paint(PageSpread spread, double zoom, int density) {
        return Edt.call(() -> {
            ImageComponent component = new ImageComponent();
            JScrollPane scroll = new JScrollPane(component);
            component.setBackground(new Color(0, true));
            component.restoreView(FitMode.ORIGINAL, zoom);
            component.setSpreadAndCenter(spread, scroll);
            component.setSize(component.getPreferredSize());
            return paint(component.getWidth() * density, component.getHeight() * density, graphics -> {
                graphics.scale(density, density);
                component.paint(graphics);
            });
        });
    }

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

    public static void checkGridIcon() {
        Edt.run(() -> {
            BufferedImage icon = render(new ReaderIcon(ReaderIconKind.PAGE_GRID, 16), 1);
            int[] raster = pixels(icon);
            long visible = Arrays.stream(raster)
                                 .filter(pixel -> icon.getColorModel().getAlpha(pixel) > 0)
                                 .count();
            assertTrue(visible > 0 && visible < raster.length, "Grid icon must have visible and transparent pixels");
        });
    }

    public static void checkThinInk(int width, int height, int logicalWidth, int logicalHeight) {
        BufferedImage source = paint(width, height, graphics -> {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(Color.BLACK);
            for (int x = 0; x < width; x += 3) {
                graphics.drawLine(x, 0, x, height - 1);
            }
        });
        Edt.run(() -> {
            ThumbnailIcon icon = new ThumbnailIcon(source);
            BufferedImage standard = render(icon, 1);
            assertEquals(logicalWidth, standard.getWidth());
            assertEquals(logicalHeight, standard.getHeight());
            for (int pixel : pixels(standard)) {
                int tone = pixel & 0xff;
                assertTrue(tone > 0 && tone < 255, "Thin black lines must leave gray ink on white");
            }
            assertArrayEquals(pixels(source), pixels(render(icon, 3)), "Preserve detail after a monitor change");
        });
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
