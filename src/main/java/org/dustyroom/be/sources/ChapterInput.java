package org.dustyroom.be.sources;

import lombok.Getter;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Bound the inflated page stream, including GIF playback, to its checked entry size. */
final class ChapterInput extends InputStream {
    private final InputStream input;
    @Getter
    private final long size;
    private final ChapterArchive owner;
    private final BooleanSupplier cancelled;
    private long remaining;
    private boolean closed;

    ChapterInput(InputStream input, long size, ChapterArchive owner, BooleanSupplier cancelled) {
        this.input = input;
        this.size = size;
        this.owner = owner;
        this.cancelled = cancelled;
        remaining = size;
    }

    @Override
    public int read() throws IOException {
        ChapterArchive.checkCancelled(cancelled);
        if (remaining == 0) {
            return -1;
        }
        int value = input.read();
        if (value == -1) {
            throw new EOFException();
        }
        remaining--;
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, buffer.length);
        if (length == 0) {
            return 0;
        }
        ChapterArchive.checkCancelled(cancelled);
        if (remaining == 0) {
            return -1;
        }
        int count = input.read(buffer, offset, (int) Math.min(remaining, length));
        if (count == -1) {
            throw new EOFException();
        }
        remaining -= count;
        return count;
    }

    @Override
    public void close() throws IOException {
        if (closed) {
            return;
        }
        closed = true;
        try {
            input.close();
        } finally {
            owner.release();
        }
    }
}
