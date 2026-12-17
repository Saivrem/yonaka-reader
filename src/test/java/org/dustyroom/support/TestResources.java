package org.dustyroom.support;

import com.google.gson.reflect.TypeToken;
import lombok.experimental.UtilityClass;
import org.dustyroom.be.io.JsonSerde;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@UtilityClass
public class TestResources {
    public static <T> T json(String path, Class<T> type) {
        try (Reader input = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            return Objects.requireNonNull(JsonSerde.read(input, TypeToken.get(type)), path);
        } catch (IOException error) {
            throw new UncheckedIOException(path, error);
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Invalid test resource " + path, error);
        }
    }

    public static String text(String path) {
        return new String(bytes(path), StandardCharsets.UTF_8);
    }

    public static BufferedImage image(String path) {
        try (InputStream input = open(path)) {
            return Objects.requireNonNull(ImageIO.read(input), path);
        } catch (IOException error) {
            throw new UncheckedIOException(path, error);
        }
    }

    public static byte[] bytes(String path) {
        try (InputStream input = open(path)) {
            return input.readAllBytes();
        } catch (IOException error) {
            throw new UncheckedIOException(path, error);
        }
    }

    private static InputStream open(String path) {
        return Objects.requireNonNull(TestResources.class.getResourceAsStream(path), path);
    }
}
