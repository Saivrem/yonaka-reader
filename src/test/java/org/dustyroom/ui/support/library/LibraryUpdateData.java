package org.dustyroom.ui.support.library;

import lombok.Getter;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Getter
final class LibraryUpdateData {
    private List<String> initialChapters;
    private List<String> splitVolumes;
    private LibrarySnapshot beforeImport;
    private String earlier;
    private int selectedRow;
    private int scrollY;
    private List<String> expectedChapters;
    private String expectedSelection;
    private int expectedScrollY;
    private String available;
    private String unavailable;
    private String checking;
    private String query;
    private String filter;
    private String sort;
    private List<String> originalTitles;
    private List<String> filteredTitles;
    private List<String> clearedTitles;
    private Map<String, String> clearSearch;
    private List<String> allTitles;
    private LibrarySnapshot batch;

    LibrarySnapshot series() {
        return series(initialChapters, Set.copyOf(initialChapters));
    }

    LibraryWork splitSeries() {
        LibraryWork original = batch.getWorks().getFirst();
        Path root = Path.of(original.getRoot());
        List<LibraryChapter> chapters = splitVolumes
                .stream()
                .map(name -> new LibrarySource(root.resolve(name).toString(), name, false))
                .map(source -> LibraryChapter.builder().id(UUID.randomUUID().toString()).source(source).build())
                .toList();
        return new LibraryWork(original.getId(), original.getTitle(), original.getRoot(), original.getAddedAt(), chapters);
    }

    LibrarySnapshot withEarlierChapter() {
        List<String> chapters = new ArrayList<>(initialChapters);
        chapters.addFirst(earlier);
        return series(chapters, Set.of(earlier));
    }

    LibrarySnapshot committedSeries() {
        Set<String> committed = new HashSet<>(initialChapters);
        committed.add(earlier);
        return withEarlierChapter().setAvailable(committed);
    }

    private LibrarySnapshot series(List<String> names, Set<String> available) {
        LibraryWork original = batch.getWorks().getFirst();
        List<LibraryChapter> chapters = names
                .stream()
                .map(name -> new LibrarySource(name, name, false))
                .map(source -> LibraryChapter.builder().id(source.getTitle()).source(source).build())
                .toList();
        LibraryWork work = new LibraryWork(original.getId(), original.getTitle(), original.getRoot(), original.getAddedAt(), chapters);
        return new LibrarySnapshot(List.of(work), available);
    }
}
