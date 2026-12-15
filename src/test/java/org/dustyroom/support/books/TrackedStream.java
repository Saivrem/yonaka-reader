package org.dustyroom.support.books;

import lombok.Getter;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;

@Getter
final class TrackedStream extends FilterInputStream {
    private int bytesRead;
    private int closes;

    TrackedStream(byte[] data) {
        super(new ByteArrayInputStream(data));
    }

    @Override
    public int read() throws IOException {
        int value = in.read();
        if (value >= 0) {
            bytesRead++;
        }
        return value;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        int count = in.read(bytes, offset, length);
        if (count > 0) {
            bytesRead += count;
        }
        return count;
    }

    @Override
    public void close() throws IOException {
        closes++;
        super.close();
    }
}
