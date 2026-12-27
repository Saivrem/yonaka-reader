package org.dustyroom.be.sources;

import lombok.extern.slf4j.Slf4j;
import org.dustyroom.be.sources.pdfium.Pdfium;
import org.dustyroom.be.utils.OSUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Properties;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Resolves a pinned local library and owns only the private copy extracted from a JAR. */
@Slf4j
final class PdfiumLibrary implements AutoCloseable {
    private static final String NAME = System.mapLibraryName("pdfium");
    private Path extracted;

    static String platform() {
        return platform(OSUtils.currentName(), System.getProperty("os.arch", ""));
    }

    static String platform(String os, String arch) {
        return switch (arch.toLowerCase(Locale.ROOT)) {
            case "aarch64", "arm64" -> OSUtils.isMac(os) ? "mac-arm64" : null;
            case "amd64", "x86_64", "x64" -> {
                if (OSUtils.isWindows(os)) {
                    yield "win-x64";
                }
                yield "Linux".equalsIgnoreCase(os) ? "linux-x64" : null;
            }
            default -> null;
        };
    }

    /** Resolve and verify on the PDFium thread immediately before loading native code. */
    Pdfium open(String platform, String override) throws IOException {
        try {
            return new Pdfium(resolve(platform, override));
        } catch (IOException | RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private Path resolve(String platform, String override) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = resource("/pdfium.properties").openStream()) {
            properties.load(input);
        }
        String expected = properties.getProperty(platform + ".sha256");
        if (!NAME.equals(properties.getProperty(platform + ".library")) || expected == null) {
            throw new IOException("Missing PDFium metadata for " + platform);
        }

        if (override != null) {
            return verify(Path.of(override), expected);
        }
        URL library = resource("/pdfium/" + platform + "/" + NAME);
        if ("file".equals(library.getProtocol())) {
            try {
                return verify(Path.of(library.toURI()), expected);
            } catch (URISyntaxException failure) {
                throw new IOException("Invalid PDFium resource path", failure);
            }
        }
        try (InputStream input = library.openStream()) {
            return extract(input, expected);
        }
    }

    private static URL resource(String name) throws IOException {
        URL url = PdfiumLibrary.class.getResource(name);
        if (url == null || !("file".equals(url.getProtocol()) || url.toExternalForm().startsWith("jar:file:"))) {
            throw new IOException("Missing local PDFium resource " + name);
        }
        return url;
    }

    Path extract(InputStream input, String expected) throws IOException {
        extracted = Files.createTempDirectory("yonaka-pdfium-").resolve(NAME);
        Files.copy(input, extracted);
        return verify(extracted, expected);
    }

    static Path verify(Path file, String expected) throws IOException {
        if (!file.isAbsolute() || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            throw new IOException("Expected an absolute path to a regular PDFium library");
        }

        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
        try (DigestInputStream input = new DigestInputStream(Files.newInputStream(file, NOFOLLOW_LINKS), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) {
            throw new IOException("PDFium SHA-256 mismatch");
        }
        return file;
    }

    @Override
    public void close() {
        if (extracted != null) {
            try {
                Files.deleteIfExists(extracted);
                Files.deleteIfExists(extracted.getParent());
                extracted = null;
            } catch (IOException failure) {
                log.warn("Could not remove the extracted PDFium library", failure);
            }
        }
    }
}
