package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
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
    private Path directory;
    private Path linkedFolder;
    private Path work;
    private int checks;

    @BeforeEach
    final void chooseDirectory(@TempDir Path temporary) throws IOException {
        directory = temporary.toRealPath();
    }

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
            Path target = root.resolve(file.getKey());
            Files.createDirectories(target.getParent());
            Files.writeString(target, file.getValue());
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
        for (Map.Entry<String, String> link : tree.getLinks().entrySet()) {
            Files.createSymbolicLink(root.resolve(link.getKey()), root.resolve(link.getValue()));
        }
        return root;
    }

    protected final void expectTree(String input, String expected) throws IOException {
        expectScan(createLibraryTree(input), expected);
    }

    private static String[] archiveEntries() {
        return json("/storage/library/scan-archive-entries.json", String[].class);
    }

    protected final void expectArchiveStamp(String name, String digest) throws IOException {
        Path archive = ImageTestFixtures.writeZip(directory.resolve(name), archiveEntries());
        String expected = Files.size(archive) + ":" + Files.getLastModifiedTime(archive).toMillis() + ":" + digest;
        List<String> stamps = new ArrayList<>();
        LibraryScanner scanner = new LibraryScanner();

        scanner.scan(directory, () -> false, event -> {
            if (event.getAccepted() != null) {
                stamps.add(event.getAccepted().getSources().getFirst().getStamp());
            }
        });

        assertEquals(List.of(expected), stamps, name);
        assertEquals(expected, scanner.rescanWork(archive).getSources().getFirst().getStamp(), name);
        assertEquals(expected, LibraryStamp.of(archive), name);
    }

    protected final void cancelDuringArchiveScan() throws IOException {
        String[] entries = archiveEntries();
        ImageTestFixtures.writeZip(directory.resolve("book.cbz"), entries);
        checks = -1;

        // Count only between the start and completion events for this file, including non-page entries.
        new LibraryScanner().scan(directory, () -> checks >= 0 && ++checks >= entries.length, event -> {
            if (event.getTotalFiles() >= 0) {
                checks = event.getFiles() == 0 ? 0 : -1;
            }
        });
    }

    protected static Stream<Named<LibraryImport>> rescanWorks() {
        LibraryImport[] works = json("/storage/library/scan-works.json", LibraryImport[].class);
        return Arrays
                .stream(works)
                .map(work -> Named.of(work.getTitle(), work));
    }

    protected final void prepareRescan(String path) throws IOException {
        work = createLibraryTree("works-input").resolve(path);
    }

    protected final void expectRescan(LibraryImport expected) throws IOException {
        prepareRescan(expected.getRoot());
        resolve(work.getParent(), expected);
        assertEquals(expected, rescan());
    }

    protected final LibraryImport rescan() throws IOException {
        return new LibraryScanner().rescanWork(work);
    }

    protected static Stream<Arguments> refreshCases() {
        String[][] cases = json("/storage/library/scan-refresh-cases.json", String[][].class);
        return Arrays
                .stream(cases)
                .map(row -> Arguments.of(row[0], Arrays.copyOfRange(row, 1, row.length)));
    }

    protected final void expectRefresh(String scenario, String[] directories) throws IOException {
        Path root = createLibraryTree("refresh-input");
        List<Path> roots = Arrays
                .stream(directories)
                .map(root::resolve)
                .toList();
        assertRefresh(root, roots, scenario);
    }

    protected final void prepareLinkedFolder() throws IOException {
        Path root = createLibraryTree("links-input");
        linkedFolder = root.resolve("alias/volume/deeper");
    }

    protected final void scanLinkedFolder() throws IOException {
        new LibraryScanner().scan(linkedFolder, () -> false, _ -> {});
    }

    protected final void expectLinkedRefreshSkipped(String scenario, boolean includeOuterRoot) throws IOException {
        prepareLinkedFolder();
        List<Path> roots = includeOuterRoot ? List.of(linkedFolder, directory.resolve("manga")) : List.of(linkedFolder);
        assertRefresh(directory, roots, scenario);
    }

    protected final void expectRedirectedRefreshSkipped() throws IOException {
        Path parent = createLibraryTree("refresh-input");
        Path chapter = parent.resolve("Standalone/issue.cbz");
        StoredChapter stored = new StoredChapter(chapter.toString(), chapter.toString(), null, LibraryStamp.of(chapter));
        LibraryOwnership owners = new LibraryOwnership(List.of(stored));
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().refresh(List.of(chapter.getParent()), List.of(), owners, () -> false, event -> {
            if (event.getTotalFiles() >= 0 && event.getFiles() == 0) {
                redirect(parent);
            }
            events.add(event);
        });
        assertEvents(parent, "refresh-redirected", events, true);
    }

    protected final void expectCaseAwareRefresh() throws IOException {
        Path root = createLibraryTree("refresh-input");
        Path original = root.resolve("Standalone");
        Path variant = root.resolve("standalone");
        boolean shared = Files.exists(variant) && Files.isSameFile(original, variant);
        if (!shared) {
            Files.createDirectory(variant);
        }
        assertRefresh(root, List.of(variant, original), shared ? "refresh-single" : "refresh-distinct");
    }

    protected final void expectMixedRefresh() throws IOException {
        Path root = createLibraryTree("refresh-input");
        String[] unreadable = json("/storage/library/scan-foreign-paths.json", String[].class);
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().refresh(List.of(root.resolve("Standalone")), List.of(unreadable), () -> false, events::add);
        assertEvents(root, "refresh-mixed", events, true, unreadable);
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
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().scan(root, () -> false, event -> {
            if (event.getTotalFiles() >= 0 && event.getFolders() == 1) {
                redirect(title);
            }
            events.add(event);
        });
        assertEvents(root, "links", events, false);
    }

    private void redirect(Path folder) {
        try {
            Path moved = Files.move(folder, directory.resolve("moved"));
            Files.createSymbolicLink(folder, moved);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public static void expectScan(Path directory, String scenario) throws IOException {
        Path root = directory.toRealPath();
        List<ScanProgress> events = new ArrayList<>();
        new LibraryScanner().scan(root, () -> false, events::add);
        assertEvents(root, scenario, events, false);
    }

    private static void assertEvents(Path directory, String scenario, List<ScanProgress> events,
                                     boolean absolute, String... unreadable) {
        ScanProgress[] steps = json("/storage/library/scan-" + scenario + ".json", ScanProgress[].class);
        List<String> rawPaths = List.of(unreadable);
        List<ScanProgress> expected = Arrays
                .stream(steps)
                .map(event -> rawPaths.contains(event.getPath()) ? event : resolve(directory, event, absolute))
                .toList();
        assertEquals(expected, events, scenario);
    }

    private static ScanProgress resolve(Path root, ScanProgress event, boolean absolute) {
        LibraryImport work = event.getAccepted();
        if (work != null) {
            resolve(root, work);
        }

        Path path = Path.of(event.getPath());
        if (absolute && !event.getPath().isEmpty()) {
            path = root.resolve(path);
        }
        return new ScanProgress(path.toString(), event.getFolders(), event.getTotalFolders(),
                event.getFiles(), event.getTotalFiles(), work, event.getAcceptedFiles(), event.getRejection());
    }

    private static void resolve(Path root, LibraryImport work) {
        work.setRoot(root.resolve(work.getRoot()).toString());
        for (LibrarySource source : work.getSources()) {
            source.setPath(root.resolve(source.getPath()).toString());
        }
    }

    protected final void scanUntilCancelled(int checksBeforeCancellation) throws IOException {
        new LibraryScanner().scan(createLibraryTree("input"), () -> ++checks > checksBeforeCancellation, _ -> {});
    }
}
