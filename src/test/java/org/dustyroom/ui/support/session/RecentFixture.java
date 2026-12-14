package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.support.LanguageFixture;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class RecentFixture extends LanguageFixture {
    @TempDir
    Path directory;
    private final RecentData data = json("/session/recent.json", RecentData.class);
    private Path source;

    protected BookState missingBook() {
        source = directory.resolve(data.getMissing());
        return position();
    }

    protected void restoreSource() throws IOException {
        Files.createDirectory(source);
    }

    protected BookState unreadableArchive() throws IOException {
        source = Files.write(directory.resolve(data.getBroken()), bytes("/session/unreadable.zip"));
        return position();
    }

    protected BookState position() {
        return json("/session/recent.json", RecentData.class).getPosition().setSourceId(source.toString());
    }

    protected void expectBook(RecentBook book, boolean available) {
        BookState expected = data.getPosition().setSourceId(source.toString());
        assertEquals(new RecentBook(expected, available, null), book);
        assertEquals(data.getProgress(), book.getProgress());
    }
}
