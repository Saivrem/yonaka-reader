package org.dustyroom.ui.support.paint;

import lombok.experimental.UtilityClass;
import org.dustyroom.ui.components.ImageComponent;
import org.dustyroom.ui.components.ThumbnailIcon;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.ThemeSample;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.util.function.Consumer;
import javax.swing.Icon;
import javax.swing.ImageIcon;

import static org.dustyroom.support.TestResources.json;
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

    public static BufferedImage render(Icon icon, int scale) {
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
                assertEquals(color.getRGB(), canvas.getRGB(20, 20), theme.getName());
            }
        });
    }

    public static void checkBrandIcon(Icon icon, int size) {
        ImageIcon asset = assertInstanceOf(ImageIcon.class, icon);
        assertEquals(size, asset.getIconWidth());
        assertEquals(size, asset.getIconHeight());
        MultiResolutionImage image = assertInstanceOf(MultiResolutionImage.class, asset.getImage());
        int pixels = 2 * size;
        BufferedImage retina = assertInstanceOf(BufferedImage.class, image.getResolutionVariant(pixels, pixels));
        assertEquals(pixels, retina.getWidth());
        assertEquals(3 * size, image.getResolutionVariant(3 * size, 3 * size).getWidth(null));
        BufferedImage painted = render(asset, 2);
        int start = size / 2;
        assertArrayEquals(retina.getRGB(start, start, size, size, null, 0, size),
                painted.getRGB(start, start, size, size, null, 0, size), "Swing must choose the 2x image");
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
            assertArrayEquals(source.getRGB(0, 0, width, height, null, 0, width),
                    painted.getRGB(0, 0, width, height, null, 0, width), "Physical pixel stripes");
        });
    }
}
