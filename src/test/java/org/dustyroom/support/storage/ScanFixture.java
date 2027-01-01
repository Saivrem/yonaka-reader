package org.dustyroom.support.storage;

import org.dustyroom.be.library.ArchiveIndex;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.utils.FileUtils;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class ScanFixture extends LanguageFixture {
    private Path directory;
    private Path linkedFolder;
    private Path work;
    private int checks;
    private LibraryOwnership previousOwners;
    private Path movedBook;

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

    /** Write real, readable CBZ chapters and image entries in the requested central-directory order. */
    public static Path writeContainer(Path path, String... entries) throws IOException {
        Path parent = Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(parent, "chapter", ".cbz");
        try {
            byte[] chapter = Files.readAllBytes(ImageTestFixtures.writeZip(temporary, "002.png", "001.png"));
            byte[] page = bytes("/books/samples/blue.png");
            Map<String, byte[]> contents = new LinkedHashMap<>();
            for (String entry : entries) {
                contents.put(entry, FileUtils.isSupportedArchive(entry) ? chapter : page);
            }
            return ImageTestFixtures.writeZip(path, contents);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    protected static Stream<Named<ScanContainer>> containers() {
        ScanContainer[] cases = json("/storage/library/scan-containers.json", ScanContainer[].class);
        return Arrays
                .stream(cases)
                .map(test -> Named.of(test.getName(), test));
    }

    protected final void expectContainer(ScanContainer test) throws IOException {
        Path path = writeContainer(directory.resolve(test.getPath()), test.getEntries());
        ArchiveIndex index = ArchiveIndex.read(path.toFile(), () -> false);
        assertEquals(test.getChapters(), index.getChapters());

        LibraryScanner scanner = new LibraryScanner();
        List<ScanProgress> accepted = new ArrayList<>();
        scanner.scan(directory, () -> false, event -> {
            if (event.getAccepted() != null || event.getRejection() != null) {
                accepted.add(event);
            }
        });
        LibraryImport expected = expectedArchive(path, test.getChapters());
        assertEquals(1, accepted.size());
        ScanProgress event = accepted.getFirst();
        assertEquals(1, event.getAcceptedFiles());
        assertEquals(expected, event.getAccepted());
        assertEquals(expected, scanner.rescanWork(path));

        List<LibrarySource> chapters = event.getAccepted().getSources();
        String stamp = chapters.getFirst().getStamp();
        assertNotNull(stamp);
        assertEquals(stamp, LibraryStamp.of(path, stamp));
        assertEquals(stamp, LibraryStamp.of(path));
        for (LibrarySource chapter : chapters) {
            assertEquals(stamp, chapter.getStamp(), chapter.getPath());
        }
    }

    private static LibraryImport expectedArchive(Path file, List<String> entries) {
        String path = file.toString();
        String title = file.getFileName().toString();
        if (entries.isEmpty()) {
            return new LibraryImport(path, title, List.of(new LibrarySource(path, title, false)));
        }
        List<LibrarySource> chapters = entries
                .stream()
                .map(entry -> new LibrarySource(SourceAddress.key(path, entry), Path.of(entry).getFileName().toString(), false))
                .toList();
        return new LibraryImport(path, title, chapters);
    }

    protected final void expectSeparateBooks() throws IOException {
        Path folder = Files.createDirectory(directory.resolve("Title"));
        Path pdf = ImageTestFixtures.writePdf(folder.resolve("2.pdf"), 1);
        Path archive = writeContainer(folder.resolve("10.cbz"), "1.zip", "logo.png");
        LibraryImport volume = new LibraryImport(folder.toString(), "Title",
                List.of(new LibrarySource(pdf.toString(), "2.pdf", false)));
        LibraryImport container = expectedArchive(archive, List.of("1.zip"));
        LibraryScanner scanner = new LibraryScanner();
        List<LibraryImport> accepted = new ArrayList<>();
        scanner.scan(directory, () -> false, event -> {
            if (event.getAccepted() != null) {
                accepted.add(event.getAccepted());
            }
        });
        assertEquals(List.of(volume, container), accepted);
        assertEquals(volume, scanner.rescanWork(folder));
    }

    protected final void expectLegacyRefresh(boolean standalone, boolean moved) throws IOException {
        Path archive = writeContainer(directory.resolve("Title/Book.zip"), "logo.png", "1.zip");
        Path folder = archive.getParent();
        String file = archive.toString();
        String owner = standalone ? file : folder.toString();
        LibraryScanner scanner = new LibraryScanner();
        LibraryImport retained = scanner.rescanWork(folder, Set.of(file));
        String oldStamp = retained.getSources().getFirst().getStamp().replace(":mixed2:", ":");
        String marker = moved ? BookMarker.create(folder) : null;
        StoredChapter previous = new StoredChapter(file, owner, marker, oldStamp);
        if (moved) {
            assertNotNull(marker);
            folder = Files.move(folder, directory.resolve("Relocated"));
            archive = folder.resolve(archive.getFileName());
        }
        List<LibraryImport> works = refreshVolumes(new LibraryOwnership(List.of(previous)));
        LibraryImport oldVolume = new LibraryImport(folder.toString(), folder.getFileName().toString(),
                List.of(new LibrarySource(archive.toString(), "Book.zip", false)));
        assertEquals(List.of(standalone ? expectedArchive(archive, List.of("1.zip")) : oldVolume), works);
        String stamp = works.getFirst().getSources().getFirst().getStamp();
        assertEquals(!standalone, LibraryStamp.sameContent(oldStamp, stamp));
    }

    protected final void moveMarkedBook(String destination) throws IOException {
        Path previous = writeContainer(directory.resolve("Series/01.cbz"), "logo.png", "old.zip");
        Path folder = previous.getParent();
        LibraryScanner scanner = new LibraryScanner();
        LibraryImport legacy = scanner.rescanWork(folder, Set.of(previous.toString()));
        StoredChapter volume = new StoredChapter(previous.toString(), folder.toString(), BookMarker.create(folder),
                legacy.getSources().getFirst().getStamp());
        Path book = writeContainer(directory.resolve("Book.cbz"), "logo.png", "1.zip", "2.zip");
        String marker = BookMarker.create(book);
        assertNotNull(marker);
        StoredChapter chapter = new StoredChapter(SourceAddress.key(book.toString(), "1.zip"),
                book.toString(), marker, LibraryStamp.of(book));
        previousOwners = new LibraryOwnership(List.of(volume, chapter));
        Files.delete(previous);
        movedBook = Files.move(book, folder.resolve(destination));
        Files.move(book.resolveSibling(".Book.cbz.yonaka"), folder.resolve("." + destination + ".yonaka"));
    }

    protected final void expectOnlyMovedChapters() {
        LibraryImport expected = expectedArchive(movedBook, List.of("1.zip", "2.zip"));
        assertEquals(List.of(expected), refreshVolumes(previousOwners));
    }

    private List<LibraryImport> refreshVolumes(LibraryOwnership ownership) {
        List<LibraryImport> works = new ArrayList<>();
        new LibraryScanner().refresh(List.of(directory), List.of(), ownership, () -> false, event -> {
            LibraryImport work = event.getAccepted();
            if (work != null) {
                ownership.match(work);
                works.add(work);
            }
        });
        return works;
    }

    protected final void expectAmbiguousArchiveRejected(String entry) throws IOException {
        Path file = writeContainer(directory.resolve("Ambiguous.zip"), "Book/1.zip", entry);
        List<String> reasons = new ArrayList<>();
        new LibraryScanner().scan(directory, () -> false, event -> {
            if (event.getRejection() != null) {
                reasons.add(event.getRejection());
            }
        });
        assertEquals(List.of("scan.archiveLayout"), reasons, file.toString());
    }

    protected final void expectArchiveStamp(String name, String digest) throws IOException {
        Path archive = ImageTestFixtures.writeZip(directory.resolve(name), archiveEntries());
        String expected = Files.size(archive) + ":" + Files.getLastModifiedTime(archive).toMillis() + ":zip2:" + digest;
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
