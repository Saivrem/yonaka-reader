package org.dustyroom.support.books;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.TestResources;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class VolumeFixture extends BookFixture {
    private VolumeCase example;
    private int position;

    protected static VolumeCase[] volumes() {
        return TestResources.json("/books/volumes.json", VolumeCase[].class);
    }

    protected void openFirstVolume(VolumeCase example) throws IOException {
        this.example = example;
        for (String name : example.getVolumes()) {
            if (example.isArchives()) {
                archive(name, example.getPages());
            } else {
                folder(name, example.getPages());
            }
        }
        open(directory.resolve(example.getSource()));
    }

    protected void checkPage(String step, Picture picture) {
        String label = example.getName() + " / " + step;
        assertEquals(example.getExpected().get(position), PageMetadata.from(directory, picture), label);
        position++;
    }

    protected void checkComplete() {
        assertEquals(example.getExpected().size(), position, example.getName());
    }
}
