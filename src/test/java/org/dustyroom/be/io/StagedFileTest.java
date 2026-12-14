package org.dustyroom.be.io;

import org.dustyroom.support.files.StagedWrite;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StagedFileTest extends StagedWrite {
    @Test
    void failedWritePreservesTargetAndRemovesTemporaryFile() throws IOException {
        writeOriginal();
        assertSame(writeFailure, assertThrows(IOException.class, this::failDuringReplacement));
        assertOnlyOriginalRemains();
    }
}
