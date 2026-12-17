package org.dustyroom.be.library;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Marker policies for a physical book. The shelf and a direct opening keep separate reading positions. */
@UtilityClass
public class BookIdentity {
    public static String at(String root) {
        return LibraryPaths.localPath(root).map(BookMarker::read).orElse(null);
    }

    public static String root(ReadingTarget target) {
        return Objects.requireNonNullElse(target.getOpeningRoot(), target.getSourceId());
    }

    public static BookSelection capture(ReadingTarget target) {
        return new BookSelection(target, current(target));
    }

    public static String current(ReadingTarget target) {
        return target.getChapterId() == null ? at(root(target)) : null;
    }

    /** Once a caller has seen a UUID, only that owner can fulfil its pending operation. */
    public static boolean matchesMarker(String expected, String observed) {
        return expected == null || expected.equals(observed);
    }

    /** Only an undisplaced owner can recover after losing its marker. */
    public static boolean canResume(String saved, String observed, boolean markerRequired) {
        return (observed == null && !markerRequired) || matchesMarker(saved, observed);
    }

    /** A selection may outlive the marker at its path. Consult the stored owner only in that case. */
    public static boolean matches(BookSelection selection, Function<BookSelection, Optional<BookState>> resume) {
        String expected = selection.getMarkerId();
        if (expected == null) {
            return true;
        }
        String observed = current(selection.getTarget());
        return observed == null ? resume.apply(selection).isPresent() : expected.equals(observed);
    }

    /** Only Refresh may reconcile a missing marker on a previously marked shelf book. */
    public static boolean matches(String root, String marker) {
        return marker == null || marker.equals(at(root));
    }

    public static boolean readable(LibraryWork work) {
        return !work.isBroken() && matches(work.getRoot(), work.getMarkerId());
    }
}
