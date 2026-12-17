package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentSelection;

import java.util.Objects;

/** Marker policies for a physical book. The shelf and a direct opening keep separate reading positions. */
@UtilityClass
public class BookIdentity {
    public static String at(String root) {
        return LibraryPaths.localPath(root).map(BookMarker::read).orElse(null);
    }

    public static String current(ReadingTarget target) {
        return at(Objects.requireNonNullElse(target.getOpeningRoot(), target.getSourceId()));
    }

    /** Direct openings fall back to the path unless a readable UUID proves replacement. */
    public static boolean replaced(String saved, String current) {
        return saved != null && current != null && !saved.equals(current);
    }

    /** A stale Recent entry must not select a different book that has already replaced it on disk. */
    public static boolean matches(RecentSelection selection) {
        String expected = selection.getMarkerId();
        return expected == null || !replaced(expected, current(selection.getTarget()));
    }

    /** Only Refresh may reconcile a missing marker on a previously marked shelf book. */
    public static boolean matches(String root, String marker) {
        return marker == null || marker.equals(at(root));
    }

    public static boolean readable(LibraryWork work) {
        return !work.isBroken() && matches(work.getRoot(), work.getMarkerId());
    }
}
