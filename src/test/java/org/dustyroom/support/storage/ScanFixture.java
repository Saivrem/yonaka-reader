package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.provider.Arguments;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class ScanFixture extends LanguageFixture {
    @TempDir
    private Path directory;
    private int checks;

    private Path createLibraryTree(String resource) throws IOException {
        ScanTree tree = json("/storage/library/scan-" + resource + ".json", ScanTree.class);
        Path root = Files.createDirectory(directory.resolve(tree.getRoot()));
        byte[] invalidPage = tree.getPage().getBytes(StandardCharsets.UTF_8);
        for (Map.Entry<String, String> archive : tree.getArchives().entrySet()) {
            Path target = root.resolve(archive.getKey());
            Files.createDirectories(target.getParent());
            ImageTestFixtures.writeZip(target, Map.of(archive.getValue(), invalidPage));
        }
        for (Map.Entry<String, String> file : tree.getFiles().entrySet()) {
            Files.writeString(root.resolve(file.getKey()), file.getValue());
        }
        for (String image : tree.getImages()) {
            Path target = root.resolve(image);
            ImageTestFixtures.writeImage(target.getParent(), target.getFileName().toString());
        }
        for (String pdf : tree.getPdfs()) {
            Path target = root.resolve(pdf);
            Files.createDirectories(target.getParent());
            ImageTestFixtures.writePdf(target, 1);
        }
        return root;
    }

    protected final void expectTree(String input, String expected) throws IOException {
        expectScan(createLibraryTree(input), expected);
    }

    protected static Stream<Arguments> refreshCases() {
        String[][] cases = json("/storage/library/scan-refresh-cases.json", String[][].class);
        return Arrays.stream(cases)
                .map(row -> Arguments.of(row[0], Arrays.copyOfRange(row, 1, row.length)));
    }

    protected final void expectRefresh(String scenario, String[] directories) throws IOException {
        Path root = createLibraryTree("refresh-input");
        List<Path> roots = Arrays.stream(directories)
                .map(root::resolve)
                .toList();
        assertRefresh(root, roots, scenario);
    }

    protected final void expectLinkedRefreshSkipped() throws IOException {
        Path root = createLibraryTree("links-input");
        Path alias = Files.createSymbolicLink(root.resolve("alias"), root.resolve("title"));
        assertRefresh(directory, List.of(alias.resolve("volume/deeper"), root), "refresh-links");
    }

    private static void assertRefresh(Path base, List<Path> roots, String scenario) {
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().refresh(roots, () -> false, events::add);
        assertEvents(base, scenario, events, true);
    }

    protected final void expectEmptyScan() throws IOException {
        expectScan(Files.createTempDirectory(directory, "empty"), "empty");
    }

    protected final void expectReplacedTitleSkipped() throws IOException {
        Path root = createLibraryTree("links-input");
        Path title = root.resolve("title");
        Files.createSymbolicLink(root.resolve("alias"), title);
        Files.createSymbolicLink(title.resolve("loop"), root);
        Files.createSymbolicLink(title.resolve("alias.zip"), title.resolve("volume/book.zip"));

        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().scan(root, () -> false, event -> {
            if (event.getTotalFiles() >= 0 && event.getFolders() == 1) {
                redirectTitle(title);
            }
            events.add(event);
        });
        assertEvents(root, "links", events, false);
    }

    private void redirectTitle(Path title) {
        try {
            Path moved = Files.move(title, directory.resolve("moved"));
            Files.createSymbolicLink(title, moved);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static void expectScan(Path directory, String scenario) throws IOException {
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().scan(directory, () -> false, events::add);
        assertEvents(directory, scenario, events, false);
    }

    private static void assertEvents(Path directory, String scenario, List<ScanProgress> events, boolean absolute) {
        ScanProgress[] steps = json("/storage/library/scan-" + scenario + ".json", ScanProgress[].class);
        List<ScanProgress> expected = Arrays.stream(steps)
                .map(event -> resolve(directory, event, absolute))
                .toList();
        assertEquals(expected, events, scenario);
    }

    private static ScanProgress resolve(Path root, ScanProgress event, boolean absolute) {
        LibraryImport work = event.getAccepted();
        if (work != null) {
            work.setRoot(root.resolve(work.getRoot()).toString());
            for (LibrarySource source : work.getSources()) {
                source.setPath(root.resolve(source.getPath()).toString());
            }
        }

        Path path = Path.of(event.getPath());
        if (absolute && !event.getPath().isEmpty()) {
            path = root.resolve(path);
        }
        return new ScanProgress(path.toString(), event.getFolders(), event.getTotalFolders(),
                event.getFiles(), event.getTotalFiles(), work, event.getAcceptedFiles(), event.getRejection());
    }

    protected final void scanUntilCancelled(int checksBeforeCancellation) throws IOException {
        new LibraryScanner().scan(createLibraryTree("input"), () -> ++checks > checksBeforeCancellation, _ -> {});
    }
}
