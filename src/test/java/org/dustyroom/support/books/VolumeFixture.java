package org.dustyroom.support.books;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.support.TestResources;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
        assertNotNull(picture, label);
        PictureMetadata metadata = picture.getMetadata();
        assertEquals(example.getExpected().get(position), List.of(metadata.getFileName(), metadata.getName()), label);
        position++;
    }

    protected void checkComplete() {
        assertEquals(example.getExpected().size(), position, example.getName());
    }
}
